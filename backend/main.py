import json
import os
import statistics
from typing import Optional

import firebase_admin
from dotenv import load_dotenv
from fastapi import FastAPI, Header, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from firebase_admin import auth as fb_auth
from firebase_admin import credentials, firestore
from google import genai
from google.genai import types
from pydantic import BaseModel

load_dotenv()

# تهيئة Firebase Admin عبر ملف الاعتماد أو الهوية الافتراضية على Cloud Run
if not firebase_admin._apps:
    cred_path = os.getenv("GOOGLE_APPLICATION_CREDENTIALS")
    if cred_path and os.path.exists(cred_path):
        firebase_admin.initialize_app(credentials.Certificate(cred_path))
    else:
        firebase_admin.initialize_app()

db = firestore.client()

# تهيئة Gemini API
gemini_api_key = os.getenv("GEMINI_API_KEY")
if not gemini_api_key:
    raise RuntimeError("يرجى ضبط متغير البيئة GEMINI_API_KEY")

genai_client = genai.Client(api_key=gemini_api_key)
GEMINI_MODEL = os.getenv("GEMINI_MODEL", "gemini-2.5-flash")

app = FastAPI(title="Shabramant Live API", version="1.0.0")

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_methods=["GET", "POST"],
    allow_headers=["*"],
)


class AssistantRequest(BaseModel):
    query: str
    category_hint: Optional[str] = None


class AssistantResponse(BaseModel):
    reply_ar: str
    target_name: Optional[str] = None
    lat: Optional[float] = None
    lng: Optional[float] = None


def verify_firebase_token(authorization: Optional[str]) -> str:
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(status_code=401, detail="مطلوب رمز مصادقة Firebase صالح")
    token = authorization.split(" ", 1)[1].strip()
    try:
        decoded = fb_auth.verify_id_token(token)
        return decoded["uid"]
    except Exception:
        raise HTTPException(status_code=401, detail="رمز المصادقة غير صالح")


def fetch_village_context(category_hint: Optional[str]) -> list[dict]:
    ref = db.collection("services")
    if category_hint:
        docs = ref.where("category", "==", category_hint).limit(30).stream()
    else:
        docs = ref.limit(40).stream()

    results = []
    for doc in docs:
        d = doc.to_dict()
        results.append({
            "name": d.get("name", ""),
            "category": d.get("category", ""),
            "isOpen": bool(d.get("isOpen", False)),
            "phone": d.get("phone", ""),
            "notes": d.get("notes", ""),
            "lat": d.get("lat"),
            "lng": d.get("lng"),
        })
    return results


@app.get("/health")
def health_check():
    return {"status": "ok", "service": "shabramant-live"}


@app.post("/api/assistant", response_model=AssistantResponse)
def village_assistant(
    payload: AssistantRequest,
    authorization: Optional[str] = Header(default=None),
):
    verify_firebase_token(authorization)
    services_data = fetch_village_context(payload.category_hint)

    prompt = f"""
أنت المساعد الصوتي الرسمي لتطبيق قرية شبرامنت الذكية (شبرامنت لايف).
جاوب بالعامية المصرية الودودة والمختصرة جداً (جملتين بحد أقصى حتى تُقرأ صوتياً بسهولة).
اعتمد فقط على البيانات الحقيقية المرفقة ولا تخترع محلات أو أرقام غير موجودة.

سؤال المواطن: {payload.query}
البيانات المتوفرة حالياً: {json.dumps(services_data, ensure_ascii=False)}

أرجع النتيجة بصيغة JSON فقط بهذه المفاتيح:
{{
  "reply_ar": "نص الرد الصوتي بالعامية",
  "target_name": "اسم أقرب مكان مطابق أو null",
  "lat": رقم خط العرض للمكان أو null,
  "lng": رقم خط الطول للمكان أو null
}}
"""
    try:
        ai_res = genai_client.models.generate_content(
            model=GEMINI_MODEL,
            contents=prompt,
            config=types.GenerateContentConfig(
                response_mime_type="application/json",
                temperature=0.2,
            ),
        )
        parsed = json.loads(ai_res.text)
        return AssistantResponse(
            reply_ar=parsed.get("reply_ar", "مفيش نتيجة مطابقة دلوقتي."),
            target_name=parsed.get("target_name"),
            lat=parsed.get("lat"),
            lng=parsed.get("lng"),
        )
    except Exception:
        raise HTTPException(status_code=500, detail="تعذر معالجة طلب الذكاء الاصطناعي حالياً")


@app.get("/api/market-summary")
def market_summary(product: str):
    docs = (
        db.collection("market_prices")
        .where("product", "==", product)
        .limit(50)
        .stream()
    )
    prices = []
    for doc in docs:
        val = doc.to_dict().get("price")
        if isinstance(val, (int, float)) and val > 0:
            prices.append(float(val))

    if not prices:
        return {"product": product, "message": "لا توجد أسعار مسجلة لهذا الصنف حالياً."}

    avg_price = round(statistics.mean(prices), 2)
    low_price = min(prices)
    high_price = max(prices)
    latest = prices[-1]

    if latest < avg_price:
        tip = "السعر الحالي أقل من المتوسط — وقت مناسب للشراء."
    elif latest > avg_price:
        tip = "السعر الحالي أعلى من المتوسط — وقت مناسب للبيع أو المقارنة."
    else:
        tip = "السعر مستقر حول المتوسط."

    return {
        "product": product,
        "count": len(prices),
        "average": avg_price,
        "min": low_price,
        "max": high_price,
        "latest": latest,
        "tip": tip,
    }
