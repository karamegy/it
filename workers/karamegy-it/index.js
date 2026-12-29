const GEMINI_API_KEY = "";
const WORKER_MODE = "dynamic-expandable-v6";
const WORKER_BUILD = "2026-12-28-r7";
const DEFAULT_AI_MODEL = "gemini-3.5-flash-lite";
const DEFAULT_PROJECT_ID = "itvp-f885b";
const DEFAULT_CACHE_TTL_MS = 60 * 1000;
const CONFIG_CACHE_TTL_MS = 60 * 1000;
const MARKET_COLLECTION = "market_prices";
const CONFIG_COLLECTION = "app_config";
const CONFIG_DOC_ID = "main";
const SECTIONS_COLLECTION = "sections_data";
const ADMINS_COLLECTION = "admins";
const USERS_COLLECTION = "users";
const STAFF_ADMIN_ACTIONS = new Set(["admin_list_staff", "admin_save_staff", "admin_delete_staff"]);
const PERMISSION_KEYS = ["businesses", "reports", "market", "alerts", "blood", "sections", "config", "delete"];
const EMAIL_ID_RE = /^[^\s/@]+@[^\s/@]+\.[^\s/@]+$/;
const LEGACY_SECTIONS = new Set(["city_alerts", "blood_requests", "city_reports"]);
const PUBLIC_REPORT_STATUSES = new Set(["approved", "in_progress", "resolved"]);
const CORS_HEADERS = { "Access-Control-Allow-Origin": "*", "Access-Control-Allow-Methods": "GET, HEAD, POST, OPTIONS", "Access-Control-Allow-Headers": "Content-Type, Authorization" };
const MARKET_PUBLIC_ACTIONS = new Set(["list_market_prices"]);
const MARKET_ADMIN_ACTIONS = new Set(["admin_list_market_prices", "admin_save_market_price", "admin_delete_market_price", "admin_bulk_market_prices"]);
const CONFIG_ADMIN_ACTIONS = new Set(["admin_get_config", "admin_save_config", "admin_save_category", "admin_delete_category"]);
const SECTION_ADMIN_ACTIONS = new Set(["admin_list_items", "admin_save_item", "admin_delete_item", "admin_bulk_items"]);
const SHORT_VALID_TOKENS = new Set(["دم", "بن", "رز", "لب", "بط", "وز"]);
const DEFAULT_STOP_WORDS = [
  "عايز", "عاوز", "اريد", "محتاج", "فين", "اين", "اقرب", "في", "من", "علي", "رقم", "تليفون", "هاتف", "عنوان", "مكان",
  "ممكن", "هات", "هاتلي", "قولي", "ابحث", "دور", "عن", "مفتوح", "شغال", "دلوقتي", "حالا", "فاتح", "شبرامنت", "الجيزه", "جيزه", "مصر", "النمرس",
  "لو", "سمحت", "اللي", "ايه", "فيه", "عندك", "موجود", "انا", "بكام", "سعر", "اسعار", "ارخص", "احسن", "مين", "بيبيع", "عند",
  "توصيل", "دليفري", "بيوصل", "موثق", "موثقه", "معتمد", "معتمده", "محلات", "محل",
  "انت", "انتي", "انتم", "احنا", "هو", "هي", "هم", "ده", "دي", "دول", "كده", "ليه", "ازاي", "امتي", "ازيك", "عامله",
  "عامل", "اخبارك", "حالك", "كيف", "صديقي", "ياصديقي", "صحبي", "صاحبي", "حبيبي", "اخويا", "شكرا", "تسلم", "تمام",
  "كويس", "الحمد", "لله", "والله", "يعني", "بص", "شوف", "قول", "كلمني", "تحكيلي", "احكيلي", "صراحه", "بصراحه",
  "فعلا", "جدا", "اوي", "خالص", "برده", "برضه", "كمان", "بس", "مش", "مفيش", "علشان", "عشان", "لكن", "النهارده", "امبارح", "بكره"
];
const DEFAULT_SERVICE_CATEGORIES = [
  ["all", "الكل"], ["pharmacies", "صيدليات ونوبتجية"], ["clinics", "أطباء وعيادات ومستشفيات"], ["labs", "معامل تحاليل وأشعة"], ["vet", "بيطري وثروة حيوانية"],
  ["transport", "مواصلات ومواقف ونقل"], ["market", "السوق والأعلاف والحبوب"], ["grocery", "سوبرماركت ومخابز وخضار"], ["food", "مطاعم ومشويات وحلويات"], ["crafts", "صنايعية وصيانة منزلية"],
  ["cars", "سيارات وميكانيكا وقطع غيار"], ["utilities", "غاز ومياه وكهرباء وإنترنت"], ["emergency", "طوارئ وشرطة وإسعاف"], ["gov", "جهات حكومية وبريد وتموين"], ["education", "مدارس وحضانات ومكتبات"],
  ["banks_atm", "بنوك وATM ومدفوعات"], ["real_estate", "عقارات وإيجارات ومواد بناء"], ["jobs_used", "وظائف وسوق المستعمل", ["وظيفه", "شغل", "مستعمل"]], ["mosques_charity", "مساجد وخير ومناسبات"], ["news_lost", "أخبار ومفقودات ووفيات", ["اخبار", "مفقود", "ضايع", "وفاه"]],
].map(([key, label, kw], i) => ({ key, label, icon: "", keywords: kw || [], active: true, sortOrder: i * 10 }));
const DEFAULT_MARKET_CATEGORIES = [
  ["feeds", "أعلاف"], ["grain", "حبوب وغلال"], ["grocery", "بقالة وتموين"], ["poultry", "دواجن وبيض"], ["meat", "لحوم"],
  ["veggies", "خضار وفاكهة"], ["fuel", "وقود وغاز"], ["construction", "مواد بناء"], ["general", "عام"],
].map(([key, label], i) => ({ key, label, icon: "", keywords: [], active: true, sortOrder: i * 10 }));
const DEFAULT_CUSTOM_SECTIONS = [
  { key: "city_alerts", label: "تنبيهات المدينة", description: "التنبيهات العاجلة لشبرامنت", publicRead: true, allowUserSubmit: false, allowAnonSubmit: false, autoApprove: false, active: true, sortOrder: 10 },
  { key: "blood_requests", label: "نداءات التبرع بالدم", description: "طلبات الدم العاجلة", publicRead: true, allowUserSubmit: false, allowAnonSubmit: false, autoApprove: false, active: true, sortOrder: 20 },
  { key: "city_reports", label: "بلاغات المواطنين", description: "شكاوى وبلاغات الأهالي", publicRead: true, allowUserSubmit: true, allowAnonSubmit: true, autoApprove: false, active: true, sortOrder: 30 },
];
const DEFAULT_CATEGORY_RULES = [
  [/(?:^| )(?:ال)?(?:صيدلي|دواء|ادويه|علاج|نوبتج)/, "pharmacies"],
  [/(?:^| )(?:ال)?(?:مستشف|عياد|دكتور|طبيب|اسنان|عظام|باطن|اطفال)/, "clinics"],
  [/(?:^| )(?:ال)?(?:تحاليل|معمل|معامل|اشع|مختبر)/, "labs"],
  [/(?:^| )(?:ال)?(?:بيطر|مواشي|ابقار|دواجن)/, "vet"],
  [/(?:^| )(?:ال)?(?:موقف|مواصلات|ميكروباص|اتوبيس|تاكس|نقل)/, "transport"],
  [/(?:^| )(?:ال)?(?:علف|علافه|اعلاف|طاحون|دش|حبوب|ذره|سوق)|(?:^| )(?:ال)?رده(?: |$)/, "market"],
  [/(?:^| )(?:ال)?(?:سوبر ماركت|بقاله|مخبز|فرن|خضار|فاكه|جزار|لحوم|لحمه)|(?:^| )(?:ال)?(?:بقال|عيش)(?: |$)/, "grocery"],
  [/(?:^| )(?:ال)?(?:مطعم|مطاعم|مشويات|كافيه|قهوه|كشري|فول|طعميه|بيتزا|شاورما|حلويات)|(?:^| )(?:ال)?اكل(?: |$)/, "food"],
  [/(?:^| )(?:ال)?(?:سباك|كهربائ|نجار|تكييف|صيانه|حداد|صنايع)/, "crafts"],
  [/(?:^| )(?:ال)?(?:ميكانيك|سيار|عربيه|عربيات|كاوتش|قطع غيار|بنزين)|(?:^| )(?:ال)?زيت(?: |$)/, "cars"],
  [/(?:^| )(?:ال)?(?:غاز|مياه|سنترال|انترنت)|(?:^| )(?:ال)?ميه(?: |$)/, "utilities"],
  [/(?:^| )(?:ال)?(?:شرطه|قسم شرطه|اسعاف|مطاف|طوارئ)/, "emergency"],
  [/(?:^| )(?:ال)?(?:مكتب بريد|حكوم|تموين|سجل مدني)/, "gov"],
  [/(?:^| )(?:ال)?(?:مسجد|جامع(?: |$)|جمعيه خير|كنيس)/, "mosques_charity"],
  [/(?:^| )(?:ال)?(?:مدرسه|مدارس|حضانه|مكتبه|معهد|جامعه|كليه)/, "education"],
  [/(?:^| )(?:ال)?(?:بنك|صراف|فيزا|atm)/, "banks_atm"],
  [/(?:^| )(?:ال)?(?:عقار|شقه|شقق|مواد بناء|اسمنت|حديد|سيراميك)/, "real_estate"],
];
const THOUSANDS_RE = /^\d{1,3}(?:,\d{3})+(?:\.\d+)?$/;
const PRICE_RE = /^(\d{1,3}(?:,\d{3})+(?:\.\d+)?|\d+(?:[.,]\d+)?)\s*(.*)$/;
const RANGE_REST_RE = /^(?:[-–—]|إلى|الى|الي)\s*\d/;
const SLUG_RE = /^[a-z0-9][a-z0-9_-]{1,47}$/;
const MODEL_RE = /^gemini-[a-z0-9.-]{2,60}$/i;
const BAD_KEYS = new Set(["__proto__", "constructor", "prototype"]);
const ALLOWED_IMAGE_MIMES = new Set(["image/jpeg", "image/png", "image/webp"]);
const ALLOWED_IMAGE_TYPES = new Set(["logo", "cover", "image", "product"]);
const IMAGE_CHUNK_SIZE = 900000;
const MAX_IMAGE_CHUNKS = 2;
const MAX_IMAGE_BASE64_LEN = IMAGE_CHUNK_SIZE * MAX_IMAGE_CHUNKS;
let servicesCache = { timestamp: 0, projectId: "", items: [] };
let pricesCache = { timestamp: 0, projectId: "", items: [] };
let sectionsCache = { timestamp: 0, projectId: "", items: [] };
let legacySectionsCache = { timestamp: 0, projectId: "", reports: [], alerts: [], blood: [] };
let configCache = { timestamp: 0, projectId: "", cfg: null, exists: false };

const getAiKey = (env) => String(env.AI_API_KEY || GEMINI_API_KEY || "").trim();
const getAiModelInfo = (env, cfg) => {
  const cm = String(cfg?.aiModel || "").trim().replace(/^models\//, "");
  if (MODEL_RE.test(cm)) return { model: cm, source: "config" };
  const em = String(env.AI_MODEL || "").trim().replace(/^models\//, "");
  if (em) return { model: em, source: "env" };
  return { model: DEFAULT_AI_MODEL, source: "default" };
};
const getProjectId = (env) => String(env.FIREBASE_PROJECT_ID || DEFAULT_PROJECT_ID).trim();
const getFbKey = (env) => String(env.FIREBASE_WEB_API_KEY || "").trim();
const getImgbbKey = (env) => String(env.IMGBB_API_KEY || "").trim();
const getImageProvider = (env) => {
  const cloud = String(env.CLOUDINARY_CLOUD_NAME || "").trim();
  const preset = String(env.CLOUDINARY_UPLOAD_PRESET || "").trim();
  const key = String(env.CLOUDINARY_API_KEY || "").trim();
  const secret = String(env.CLOUDINARY_API_SECRET || "").trim();
  if (cloud && key && secret) return "cloudinary_signed";
  if (cloud && preset) return "cloudinary_unsigned";
  if (getImgbbKey(env)) return "imgbb";
  return "firestore";
};
async function sha1Hex(text) {
  const buf = await crypto.subtle.digest("SHA-1", new TextEncoder().encode(text));
  return [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, "0")).join("");
}
const splitList = (v, lower = false) => String(v || "").split(/[,\s]+/).map((s) => (lower ? s.trim().toLowerCase() : s.trim())).filter(Boolean);
const getAdminUids = (env) => splitList(env.ADMIN_UIDS);
const getAdminEmails = (env) => splitList(env.ADMIN_EMAILS, true);
const isSuperAdminUser = (env, u) => Boolean(u?.uid && (getAdminUids(env).includes(u.uid) || (u.isGoogle && u.emailVerified && u.email && getAdminEmails(env).includes(u.email))));
const isValidAdminId = (id) => { const s = String(id || "").trim(); return isValidId(s) || EMAIL_ID_RE.test(s.toLowerCase()); };
const makeAllPerms = (val = true, staff = val) => ({ businesses: val, reports: val, market: val, alerts: val, blood: val, sections: val, config: val, delete: val, staff });
const defaultModeratorPerms = () => ({ businesses: true, reports: true, market: true, alerts: true, blood: true, sections: false, config: false, delete: false, staff: false });
function sanitizePermissions(raw, isSuper = false) {
  if (isSuper) return makeAllPerms(true, true);
  const srcObj = raw && typeof raw === "object" && !Array.isArray(raw) ? raw : defaultModeratorPerms();
  const out = { staff: false };
  for (const k of PERMISSION_KEYS) out[k] = Boolean(srcObj[k]);
  return out;
}
function parseAdminDoc(doc) {
  if (!doc?.fields) return null;
  const fullName = String(doc.name || ""), d = Object.fromEntries(Object.entries(doc.fields).map(([k, v]) => [k, parseFirestoreValue(v)]));
  const id = fullName.includes("/") ? fullName.split("/").pop() : "";
  if (!id) return null;
  const role = String(d.role || "moderator").trim() === "super_admin" ? "super_admin" : "moderator";
  const isSuper = role === "super_admin";
  return {
    id, name: String(d.name || d.label || "").trim(), email: String(d.email || "").trim().toLowerCase(),
    uid: String(d.uid || "").trim(), role, active: d.active !== false,
    permissions: sanitizePermissions(d.permissions, isSuper),
    notes: String(d.notes || "").trim(),
    createdAt: d.createdAt || null, updatedAt: d.updatedAt || null,
    updatedBy: String(d.updatedBy || "").trim(), updatedByEmail: String(d.updatedByEmail || "").trim(),
  };
}
async function resolveAdminAccess(env, user, idToken) {
  if (!user?.uid) return { isAdmin: false, isSuperAdmin: false, role: "user", permissions: makeAllPerms(false, false), adminDocId: "", label: "" };
  if (isSuperAdminUser(env, user)) {
    return { isAdmin: true, isSuperAdmin: true, role: "super_admin", permissions: makeAllPerms(true, true), adminDocId: user.uid, label: user.displayName || "المدير العام" };
  }
  if (!user.isGoogle || !idToken) {
    return { isAdmin: false, isSuperAdmin: false, role: "user", permissions: makeAllPerms(false, false), adminDocId: "", label: "" };
  }
  const candidates = [user.uid];
  if (user.emailVerified && user.email) candidates.push(user.email.toLowerCase());
  for (const docId of candidates) {
    const res = await fsDocRequest(`${fsBaseUrl(env)}/${ADMINS_COLLECTION}/${encodeURIComponent(docId)}`, { headers: { Authorization: `Bearer ${idToken}` } }, "admin lookup", parseAdminDoc);
    if (res.doc && res.doc.active !== false) {
      const isSuper = res.doc.role === "super_admin";
      return {
        isAdmin: true, isSuperAdmin: isSuper, role: res.doc.role,
        permissions: sanitizePermissions(res.doc.permissions, isSuper),
        adminDocId: res.doc.id, label: res.doc.name || user.displayName || user.email || "مشرف",
      };
    }
  }
  return { isAdmin: false, isSuperAdmin: false, role: "user", permissions: makeAllPerms(false, false), adminDocId: "", label: "" };
}
const hasPerm = (access, perm) => Boolean(access?.isAdmin && (access.isSuperAdmin || !perm || access.permissions?.[perm] === true));
const sectionRequiredPerm = (sec) => sec === "city_reports" ? "reports" : sec === "city_alerts" ? "alerts" : sec === "blood_requests" ? "blood" : "sections";
function parseUserDoc(doc) {
  if (!doc?.fields) return null;
  const fullName = String(doc.name || ""), d = Object.fromEntries(Object.entries(doc.fields).map(([k, v]) => [k, parseFirestoreValue(v)]));
  const uid = String(d.uid || (fullName.includes("/") ? fullName.split("/").pop() : "")).trim();
  if (!uid) return null;
  return {
    uid,
    displayName: String(d.displayName || d.name || "").trim(),
    email: String(d.email || "").trim().toLowerCase(),
    photoUrl: sanitizeHttps(d.photoUrl || ""),
    emailVerified: Boolean(d.emailVerified),
    lastSeenAt: d.lastSeenAt || d.updatedAt || null,
    updatedAt: d.updatedAt || null,
  };
}
async function upsertGoogleUserProfile(env, idToken, user) {
  if (!user?.uid || !user.isGoogle || !idToken) return;
  const now = new Date().toISOString();
  const fields = {
    uid: user.uid,
    displayName: sanitizeText(user.displayName || "", 80),
    email: String(user.email || "").trim().toLowerCase(),
    photoUrl: sanitizeHttps(user.photoUrl || ""),
    emailVerified: Boolean(user.emailVerified),
    lastSeenAt: now,
    updatedAt: now,
  };
  try {
    await patchDocFields(env, idToken, USERS_COLLECTION, user.uid, fields, parseUserDoc, "user profile upsert");
  } catch {
    // تجاهل صامت لو لم تُنشر قواعد مجموعة users بعد
  }
}
const invalidateCache = () => { servicesCache = { timestamp: 0, projectId: "", items: [] }; };
const invalidateMarketCache = () => { pricesCache = { timestamp: 0, projectId: "", items: [] }; };
const invalidateSectionsCache = () => { sectionsCache = { timestamp: 0, projectId: "", items: [] }; legacySectionsCache = { timestamp: 0, projectId: "", reports: [], alerts: [], blood: [] }; };
const invalidateConfigCache = () => { configCache = { timestamp: 0, projectId: "", cfg: null, exists: false }; };
const normalizeAr = (t) => String(t || "").toLowerCase().replace(/[\u064B-\u065F\u0670]/g, "").replace(/[إأآا]/g, "ا").replace(/ة/g, "ه").replace(/[ىئ]/g, "ي").replace(/ؤ/g, "و").replace(/[^\p{L}\p{N}\s]/gu, " ").replace(/\s+/g, " ").trim();
const normalizeDigits = (s) => String(s || "").replace(/[\u0660-\u0669]/g, (d) => String(d.charCodeAt(0) - 0x0660)).replace(/[\u06F0-\u06F9]/g, (d) => String(d.charCodeAt(0) - 0x06F0)).replace(/\u066B/g, ".").replace(/\u066C/g, ",");
const normalizeSlug = (v) => { const s = String(v || "").trim().toLowerCase(); return SLUG_RE.test(s) ? s : ""; };
const getStopWords = (cfg) => new Set([...DEFAULT_STOP_WORDS, ...(Array.isArray(cfg?.extraStopWords) ? cfg.extraStopWords.map(normalizeAr).filter(Boolean) : [])]);
const hasCoords = (i) => typeof i?.lat === "number" && typeof i?.lng === "number";
const isValidId = (id) => /^[A-Za-z0-9_-]{3,100}$/.test(String(id || ""));
const sortUpdatedDesc = (list) => [...list].sort((a, b) => String(b.updatedAt || "").localeCompare(String(a.updatedAt || "")));
const sortByOrder = (list) => [...list].sort((a, b) => (a.sortOrder ?? 100) - (b.sortOrder ?? 100) || String(a.key || "").localeCompare(String(b.key || "")));
const sanitizeText = (v, max) => String(v || "").replace(/\s+/g, " ").trim().slice(0, max);
const sanitizeSpeech = (t) => String(t || "").replace(/[*_`#]+/g, "").replace(/\s+/g, " ").trim();
const jsonRes = (data, status = 200) => new Response(JSON.stringify(data), { status, headers: { "Content-Type": "application/json; charset=utf-8", ...CORS_HEADERS } });
const sanitizeHttps = (v) => { try { const u = new URL(String(v || "").trim()); return u.protocol === "https:" ? u.toString() : ""; } catch { return ""; } };
const toFinite = (v) => { if (typeof v === "number" && Number.isFinite(v)) return v; if (typeof v === "string" && v.trim() !== "") { const n = Number(v.trim()); return Number.isFinite(n) ? n : null; } return null; };
const toCoord = (v, min, max) => { const n = toFinite(v); return n === null || n < min || n > max ? null : n; };
const getBearer = (req) => { const h = req.headers.get("Authorization") || ""; return h.startsWith("Bearer ") ? h.slice(7).trim() : ""; };
const hasOwn = (o, k) => Object.prototype.hasOwnProperty.call(o || {}, k);
const fsBaseUrl = (env) => `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(getProjectId(env))}/databases/(default)/documents`;
const encodeFields = (obj) => Object.fromEntries(Object.entries(obj).map(([k, v]) => [k, encodeFirestoreValue(v)]));
const parseStringList = (raw, maxItems = 25, maxLen = 40) => [...new Set((Array.isArray(raw) ? raw : typeof raw === "string" ? raw.split(/[,،\n]+/) : []).map((x) => sanitizeText(x, maxLen)).filter(Boolean))].slice(0, maxItems);
const isExpired = (iso) => { if (!iso) return false; const t = Date.parse(String(iso)); return Number.isFinite(t) && t < Date.now(); };

function inferCategory(q, cfg) {
  const n = normalizeAr(q);
  const qWords = n.split(" ").filter(Boolean);
  const cats = Array.isArray(cfg?.serviceCategories) ? cfg.serviceCategories.filter((c) => c.active !== false) : DEFAULT_SERVICE_CATEGORIES;
  for (const c of cats) {
    if (c.key === "all" || !Array.isArray(c.keywords)) continue;
    for (const kw of c.keywords) {
      const nk = normalizeAr(kw);
      if (nk.length < 2) continue;
      if (nk.includes(" ")) {
        if (` ${n} `.includes(` ${nk} `)) return c.key;
      } else if (tokenMatchesWords(qWords, nk)) {
        return c.key;
      }
    }
  }
  const activeKeys = new Set(cats.map((c) => c.key));
  return DEFAULT_CATEGORY_RULES.find(([re, k]) => activeKeys.has(k) && re.test(n))?.[1] || "";
}
function sanitizeExtra(raw, depth = 0) {
  if (!raw || typeof raw !== "object" || Array.isArray(raw) || depth > 2) return {};
  const out = {};
  for (const [k, v] of Object.entries(raw)) {
    if (Object.keys(out).length >= 30) break;
    const key = String(k || "").trim();
    if (!key || key.length > 40 || BAD_KEYS.has(key) || /[./$\s]/.test(key)) continue;
    if (v === null || typeof v === "boolean") out[key] = v;
    else if (typeof v === "number") out[key] = Number.isFinite(v) ? v : null;
    else if (typeof v === "string") out[key] = sanitizeText(v, 500);
    else if (Array.isArray(v)) out[key] = v.slice(0, 30).map((x) => (typeof x === "string" ? sanitizeText(x, 200) : typeof x === "number" && Number.isFinite(x) ? x : typeof x === "boolean" ? x : x && typeof x === "object" && depth < 2 ? sanitizeExtra(x, depth + 1) : null)).filter((x) => x !== null);
    else if (typeof v === "object") out[key] = sanitizeExtra(v, depth + 1);
  }
  return out;
}

export default {
  async fetch(request, env, ctx) {
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: CORS_HEADERS });
    const url = new URL(request.url), path = url.pathname.replace(/\/+$/, "") || "/";
    if (path === "/favicon.ico") return new Response(null, { status: 204 });
    if ((request.method === "GET" || request.method === "HEAD") && path.startsWith("/img/")) return handleServeImage(path.slice(5), env, request, ctx);
    if (path !== "/" && path !== "/api/assistant") return jsonRes({ reply_ar: "المسار غير موجود.", lat: null, lng: null, places: [] }, 404);
    const hasAiKey = Boolean(getAiKey(env)), fbKey = getFbKey(env);
    const requireAuthPublic = Boolean(fbKey) && String(env.REQUIRE_AUTH || "false").toLowerCase() === "true";
    if (request.method === "GET") {
      if (url.searchParams.get("test") === "diag") {
        const diagAuth = await requireAdmin(env, getBearer(request), "config");
        if (diagAuth.errorResponse) return diagAuth.errorResponse;
        return handleDiag(env, fbKey, requireAuthPublic);
      }
      const { cfg } = await loadAppConfig(env, "", false), ai = getAiModelInfo(env, cfg), imgProvider = getImageProvider(env);
      return jsonRes({ status: "ok", service: "shabramant-assistant", mode: WORKER_MODE, worker_build: WORKER_BUILD, has_ai_key: hasAiKey, has_ai_model: Boolean(ai.model), ai_model: ai.model, has_firebase_web_api_key: Boolean(fbKey), has_image_storage: true, image_provider: imgProvider, imgbb_configured: Boolean(getImgbbKey(env)), auth_enforced_public: requireAuthPublic, karam_ai_enabled: true });
    }
    if (request.method !== "POST") return jsonRes({ reply_ar: "الطريقة غير مدعومة.", lat: null, lng: null, places: [] }, 405);
    const idToken = getBearer(request);
    let body;
    try { body = await request.json(); } catch { return jsonRes({ reply_ar: "صيغة الطلب غير صحيحة.", lat: null, lng: null, places: [] }, 400); }
    const action = String(body?.action || "assistant").trim();
    if (CONFIG_ADMIN_ACTIONS.has(action)) return handleConfigAction(action, body, env, idToken);
    const { cfg } = await loadAppConfig(env, idToken, false), hasAiModel = Boolean(getAiModelInfo(env, cfg).model);
    if (action === "get_session" || action === "get_my_businesses") {
      const auth = await requireGoogleAuth(env, idToken);
      if (auth.errorResponse) return auth.errorResponse;
      const [access] = await Promise.all([
        resolveAdminAccess(env, auth.user, auth.idToken),
        upsertGoogleUserProfile(env, auth.idToken, auth.user),
      ]);
      const profile = toSessionInfo(auth.user, access);
      if (action === "get_session") return jsonRes({ ok: true, isAdmin: access.isAdmin, isSuperAdmin: access.isSuperAdmin, role: access.role, permissions: access.permissions, profile });
      const res = await runServicesQuery(env, auth.idToken, "ownerUid", auth.user.uid, 50);
      if (res.error) return jsonRes({ ok: false, error: res.error, reply_ar: "تعذّر تحميل أنشطتك حالياً." }, 502);
      return jsonRes({ ok: true, isAdmin: access.isAdmin, isSuperAdmin: access.isSuperAdmin, role: access.role, permissions: access.permissions, profile, businesses: sortUpdatedDesc(res.items).map(toOwnerPlace) });
    }
    if (action === "admin_dashboard_stats") return handleAdminDashboardStats(env, idToken, cfg);
    if (action === "admin_list_users") return handleAdminListUsers(env, idToken);
    if (STAFF_ADMIN_ACTIONS.has(action)) return handleStaffAdminAction(action, body, env, idToken);
    if (action === "upload_image") return handleUploadImage(body, env, idToken, url.origin);
    if (action === "submit_business") return handleSubmitBusiness(body, env, idToken, cfg);
    if (action === "update_my_business" || action === "resubmit_business" || action === "toggle_open") return handleOwnerMutation(action, body, env, idToken, cfg);
    if (action === "submit_item") return handleSectionAction(action, body, env, idToken, cfg);
    if (action === "admin_list_businesses" || action === "admin_review_business" || action === "admin_delete_business") return handleAdminAction(action, body, env, idToken);
    if (MARKET_ADMIN_ACTIONS.has(action)) return handleMarketPricesAction(action, body, env, idToken, cfg);
    if (SECTION_ADMIN_ACTIONS.has(action)) return handleSectionAction(action, body, env, idToken, cfg);
    if (requireAuthPublic) {
      if (!idToken) return jsonRes({ reply_ar: "يلزم تسجيل الدخول أولاً.", lat: null, lng: null, places: [] }, 401);
      if (!(await verifyFirebaseToken(fbKey, idToken))) return jsonRes({ reply_ar: "الجلسة غير صالحة، أعد فتح التطبيق.", lat: null, lng: null, places: [] }, 401);
    }
    if (action === "karam_ai_chat") return handleKaramAiChat(body, env, cfg);
    if (action === "get_app_config") return jsonRes({ ok: true, config: toPublicConfig(cfg) });
    if (MARKET_PUBLIC_ACTIONS.has(action)) return handleMarketPricesAction(action, body, env, idToken, cfg);
    if (action === "list_items") return handleSectionAction(action, body, env, idToken, cfg);
    const categoryHint = String(body?.category_hint || "all").trim();
    if (action === "get_business_profile") {
      const id = String(body?.service_id || body?.serviceId || "").trim();
      if (!isValidId(id)) return jsonRes({ ok: false, reply_ar: "معرّف النشاط غير صالح." }, 400);
      const { items } = await loadApprovedServices(env, idToken, false, cfg);
      let found = items.find((x) => x.id === id) || null;
      if (!found) { const direct = await readBusinessById(env, idToken, id); if (direct.doc?.status === "approved") found = direct.doc; }
      return found ? jsonRes({ ok: true, business: toPublicPlace(found) }) : jsonRes({ ok: false, reply_ar: "البروفايل غير متاح أو قيد المراجعة." }, 404);
    }
    if (action === "browse_category") {
      const { items } = await loadApprovedServices(env, idToken, false, cfg);
      const filtered = categoryHint && categoryHint !== "all" ? items.filter((i) => i.category === categoryHint) : items;
      return jsonRes({ reply_ar: "", lat: null, lng: null, places: [...filtered].sort((a, b) => Number(b.verified) - Number(a.verified)).slice(0, 50).map(toPublicPlace), source: "firestore" });
    }
    const query = String(body?.query || "").trim();
    if (!query) return jsonRes({ reply_ar: "ما سمعتش سؤالك كويس، جرّب تتكلم أو تكتب تاني.", is_chat: true, lat: null, lng: null, places: [] });
    const history = parseHistory(body?.history), normQuery = normalizeAr(query), stopWords = getStopWords(cfg);
    const communityContext = sanitizeText(body?.community_context || "", 1200);
    const qWords = normQuery.split(" ").filter(Boolean);
    const extraPrice = cfg.extraPriceKeywords.some((k) => { const nk = normalizeAr(k); return nk.length >= 2 && (nk.includes(" ") ? ` ${normQuery} `.includes(` ${nk} `) : tokenMatchesWords(qWords, nk)); });
    const wantsOpen = /(?:^| )(?:مفتوح|شغال|فاتح|نوبتج)/.test(normQuery);
    const wantsDelivery = /(?:^| )(?:توصيل|دليفري|بيوصل|يوصل)/.test(normQuery);
    const wantsPrice = /(?:^| )(?:بكام|سعر|اسعار|ارخص|اغلي|تكلف|بورص)/.test(normQuery) || extraPrice;
    const wantsVerified = /(?:^| )(?:موثق|موثقه|معتمد|معتمده|مضمون)/.test(normQuery);
    const wantsReports = /(?:^| )(?:ال)?(?:بلاغ|بلاغات|شكوي|شكاوي|عطل|اعطال|انقطاع|ماسور|صرف صحي|قمام|زبال|اناره|حفره)/.test(normQuery);
    const wantsAlerts = /(?:^| )(?:ال)?(?:تنبيه|تنبيهات|تحذير|اخبار(?: |$)|عاجل|اعلان|اعلانات|اشعار)/.test(normQuery) && !/(?:^| )اخبارك/.test(normQuery);
    const wantsBlood = /(?:^| )(?:تبرع|فصيل|فصائل|بنك الدم|محتاج دم|عايز دم)|(?:^| )دم(?: |$)/.test(normQuery);
    const inferredCat = inferCategory(query, cfg);
    const hasExplicitFilter = wantsOpen || wantsDelivery || wantsPrice || wantsVerified;
    const intents = {
      wantsOpen, wantsDelivery, wantsPrice, wantsVerified, wantsReports, wantsAlerts, wantsBlood,
      category: inferredCat || (hasExplicitFilter && categoryHint && categoryHint !== "all" ? categoryHint : ""),
    };
    const searchTokens = extractSearchTokens(query, stopWords);
    const hasSearchTrigger = /(?:^| )(?:عايز|عاوز|اريد|محتاج|فين|اين|اقرب|رقم|تليفون|عنوان|مكان|محل|محلات|ابحث|دور|بيبيع|موجود|بكام|سعر|اسعار|كابتن|مستعمل|وظيفه|توصيله|مفقود)/.test(normQuery);
    const hasLocalIntent = Boolean(intents.category || hasExplicitFilter || wantsReports || wantsAlerts || wantsBlood);
    const isCasualChat = !hasLocalIntent && !hasSearchTrigger && (
      /^(?:ازيك|ازي حالك|كيف حالك|عامل ايه|عامله ايه|اخبارك ايه|السلام عليكم|وعليكم السلام|اهلا|مرحبا|هلا|هاي|صباح الخير|مساء الخير|صباح النور|مساء النور|صديقي|يا صديقي|شكرا|تسلم|تمام|الحمد لله|انت مين|من انت|عرفني بنفسك)(?: |$)/.test(normQuery)
      || searchTokens.length === 0
    );
    if (isCasualChat && hasAiKey && hasAiModel) {
      const aiReply = await replyWithGemini(env, query, history, [], intents, servicesCache.items.length || 0, [], [], cfg, "");
      if (aiReply) {
        return jsonRes({
          reply_ar: sanitizeSpeech(aiReply.reply_ar), is_chat: true, lat: null, lng: null,
          places: [], market_prices: [], section_items: [], source: "gemini",
        });
      }
    }
    const [svcRes, secRes, legacyRes, mpRes] = await Promise.all([
      loadApprovedServices(env, idToken, false, cfg),
      loadPublicSectionsData(env, idToken, cfg, false),
      loadLegacyPublicSections(env, idToken, cfg, false),
      loadMarketPrices(env, idToken, { includeInactive: false }, cfg),
    ]);
    const publicMatched = rankServices(svcRes.items, query, intents, cfg).map(toPublicPlace);
    const mpRequireHit = !(intents.wantsPrice || /(?:^| )(?:ال)?(?:بورص|شكار|شيكار|طن)/.test(normQuery));
    const marketPrices = scoreTextItems(mpRes.items, query, stopWords, (x) => `${x.item} ${x.unit} ${x.notes} ${x.category}`, 12, mpRequireHit).map((x) => ({ item: x.item, price: x.price, price_egp: x.priceValue, unit: x.unit, category: x.category, notes: x.notes }));
    const allSectionPool = [...legacyRes.reports, ...legacyRes.alerts, ...legacyRes.blood, ...secRes.items];
    if (cfg.announcement) {
      allSectionPool.push({ id: "cfg_announcement", section: "city_alerts", title: "إعلان الإدارة", message: cfg.announcement, body: cfg.announcement, details: "", category: "general", type: "إعلان", bloodType: "", location: cfg.cityName, address: cfg.cityName, phone: "", whatsapp: "", price: "", unit: "", lat: null, lng: null, tags: ["اعلان", "تنبيه"], status: "approved", active: true, pinned: true, sortOrder: 0, adminNote: "", updatedAt: cfg.updatedAt });
    }
    const secLabelMap = buildSectionLabelMap(cfg);
    const matchedSecs = scoreTextItems(allSectionPool, query, stopWords, (x) => sectionSearchText(x, secLabelMap), 8, true);
    const mergedSecs = [];
    const seenSec = new Set();
    const pushSec = (x) => { const k = `${x.section}:${x.id}`; if (!seenSec.has(k) && mergedSecs.length < 8) { seenSec.add(k); mergedSecs.push(x); } };
    for (const x of matchedSecs) pushSec(x);
    if (intents.wantsReports) for (const r of legacyRes.reports.slice(0, 5)) pushSec(r);
    if (intents.wantsAlerts) {
      for (const a of legacyRes.alerts.slice(0, 4)) pushSec(a);
      if (cfg.announcement) pushSec(allSectionPool[allSectionPool.length - 1]);
    }
    if (intents.wantsBlood) for (const b of legacyRes.blood.slice(0, 4)) pushSec(b);
    const sectionItems = mergedSecs.map((x) => toAssistantSectionItem(x, secLabelMap));
    if (hasAiKey && hasAiModel) {
      const aiReply = await replyWithGemini(env, query, history, publicMatched, intents, svcRes.items.length, marketPrices, sectionItems, cfg, communityContext);
      if (aiReply) {
        const isPureChat = aiReply.isChat === true;
        const chosen = !isPureChat && publicMatched.length > 0 && aiReply.bestIndex >= 0 ? publicMatched[aiReply.bestIndex] || publicMatched[0] : null;
        const chosenSec = !isPureChat && !chosen ? sectionItems.find((x) => hasCoords(x)) || null : null;
        const navTarget = chosen && hasCoords(chosen) ? chosen : chosenSec;
        return jsonRes({
          reply_ar: sanitizeSpeech(aiReply.reply_ar), is_chat: isPureChat, lat: navTarget ? navTarget.lat : null, lng: navTarget ? navTarget.lng : null,
          places: isPureChat ? [] : publicMatched, market_prices: isPureChat ? [] : marketPrices, section_items: isPureChat ? [] : sectionItems,
          best_index: chosen ? aiReply.bestIndex : undefined,
          source: isPureChat ? "gemini" : chosen ? "firestore" : sectionItems.length > 0 ? "sections_data" : marketPrices.length > 0 ? "market_prices" : communityContext ? "community" : "gemini",
        });
      }
    }
    if (publicMatched.length > 0) {
      const first = publicMatched[0], p = first.matchedProducts?.[0];
      let reply = `أقرب نتيجة مسجلة هي: ${first.name}${first.verified ? " (موثق من الإدارة)" : ""}`;
      if (p && typeof p.price === "number") reply += `، سعر ${p.name}: ${p.price} جنيه${p.unit ? ` لل${p.unit}` : ""}`;
      if (first.address) reply += `، العنوان: ${first.address}`;
      if (first.phone) reply += `، الهاتف: ${first.phone}`;
      return jsonRes({ reply_ar: `${reply}.`, is_chat: false, lat: hasCoords(first) ? first.lat : null, lng: hasCoords(first) ? first.lng : null, places: publicMatched, market_prices: marketPrices, section_items: sectionItems, best_index: 0, source: "firestore" });
    }
    if (sectionItems.length > 0) {
      const firstSec = sectionItems.find((x) => hasCoords(x)) || null;
      return jsonRes({ reply_ar: `المسجل حالياً في التطبيق: ${sectionItems.slice(0, 2).map((s) => `${s.section_label}: ${s.title}${s.address ? ` (${s.address})` : ""}`).join("، ")}.`, is_chat: false, lat: firstSec ? firstSec.lat : null, lng: firstSec ? firstSec.lng : null, places: [], market_prices: marketPrices, section_items: sectionItems, source: "sections_data" });
    }
    if (marketPrices.length > 0) return jsonRes({ reply_ar: `حسب بورصة الأسعار المسجلة حالياً: ${marketPrices.slice(0, 3).map((m) => `${m.item}: ${m.price}`).join("، ")}.`, is_chat: false, lat: null, lng: null, places: [], market_prices: marketPrices, section_items: sectionItems, source: "market_prices" });
    return jsonRes({ reply_ar: "حصل تأخير مؤقت في الرد، جرّب تسأل تاني كمان ثانية.", is_chat: true, lat: null, lng: null, places: [] });
  },
};

function detectImageMimeFromBase64(b64) {
  try {
    const bin = atob(b64.slice(0, 24)), bytes = Uint8Array.from(bin, (c) => c.charCodeAt(0));
    if (bytes.length >= 3 && bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff) return "image/jpeg";
    if (bytes.length >= 8 && bytes[0] === 0x89 && bytes[1] === 0x50 && bytes[2] === 0x4e && bytes[3] === 0x47 && bytes[4] === 0x0d && bytes[5] === 0x0a && bytes[6] === 0x1a && bytes[7] === 0x0a) return "image/png";
    if (bytes.length >= 12 && bytes[0] === 0x52 && bytes[1] === 0x49 && bytes[2] === 0x46 && bytes[3] === 0x46 && bytes[8] === 0x57 && bytes[9] === 0x45 && bytes[10] === 0x42 && bytes[11] === 0x50) return "image/webp";
  } catch { return ""; }
  return "";
}
async function handleUploadImage(body, env, idToken, origin = "") {
  const auth = await requireGoogleAuth(env, idToken);
  if (auth.errorResponse) return auth.errorResponse;
  const provider = getImageProvider(env);
  const rawType = String(body?.image_type || body?.imageType || "logo").trim().toLowerCase();
  const imageType = ALLOWED_IMAGE_TYPES.has(rawType) ? rawType : "image";
  const rawB64 = String(body?.image_base64 || body?.imageBase64 || "").trim();
  const dataUriMatch = rawB64.match(/^data:(image\/[a-z0-9.+-]+);base64,([\s\S]+)$/i);
  const cleanB64 = (dataUriMatch ? dataUriMatch[2] : rawB64).replace(/\s+/g, "");
  if (!cleanB64 || cleanB64.length < 32 || !/^[A-Za-z0-9+/=]+$/.test(cleanB64)) return jsonRes({ ok: false, reply_ar: "بيانات الصورة غير صالحة." }, 400);
  const mimeType = detectImageMimeFromBase64(cleanB64);
  if (!ALLOWED_IMAGE_MIMES.has(mimeType)) return jsonRes({ ok: false, reply_ar: "نوع الصورة غير مدعوم. استخدم JPG أو PNG أو WEBP حقيقية." }, 400);
  if (cleanB64.length > MAX_IMAGE_BASE64_LEN) return jsonRes({ ok: false, reply_ar: "حجم الصورة كبير جداً، اختر صورة أصغر." }, 413);
  try {
    let uploadedUrl = "";
    if (provider === "cloudinary_signed" || provider === "cloudinary_unsigned") {
      const cloud = String(env.CLOUDINARY_CLOUD_NAME || "").trim(), form = new FormData();
      form.append("file", `data:${mimeType};base64,${cleanB64}`);
      if (provider === "cloudinary_signed") {
        const key = String(env.CLOUDINARY_API_KEY || "").trim(), secret = String(env.CLOUDINARY_API_SECRET || "").trim();
        const timestamp = String(Math.floor(Date.now() / 1000)), folder = `shabramant/${imageType}`;
        const signature = await sha1Hex(`folder=${folder}&timestamp=${timestamp}${secret}`);
        form.append("api_key", key); form.append("timestamp", timestamp); form.append("folder", folder); form.append("signature", signature);
      } else form.append("upload_preset", String(env.CLOUDINARY_UPLOAD_PRESET || "").trim());
      const res = await fetchWithTimeout(`https://api.cloudinary.com/v1_1/${encodeURIComponent(cloud)}/image/upload`, { method: "POST", body: form }, 20000);
      const raw = await res.text(); let data = null; try { data = JSON.parse(raw); } catch { data = null; }
      if (!res.ok) return jsonRes({ ok: false, error: data?.error?.message || raw.slice(0, 300), reply_ar: `فشل رفع الصورة إلى Cloudinary: ${data?.error?.message || res.status}` }, 502);
      uploadedUrl = sanitizeHttps(data?.secure_url || data?.url || "");
    } else if (provider === "imgbb") {
      const form = new FormData(); form.append("image", cleanB64);
      const res = await fetchWithTimeout(`https://api.imgbb.com/1/upload?key=${encodeURIComponent(getImgbbKey(env))}`, { method: "POST", body: form }, 20000);
      const raw = await res.text(); let data = null; try { data = JSON.parse(raw); } catch { data = null; }
      if (!res.ok || !data?.success) { const msg = data?.error?.message || raw.slice(0, 300); return jsonRes({ ok: false, error: msg, reply_ar: `فشل رفع الصورة إلى ImgBB: ${msg || res.status}` }, 502); }
      uploadedUrl = sanitizeHttps(data?.data?.url || data?.data?.display_url || data?.data?.image?.url || "");
    } else {
      const imgId = `img_${Date.now().toString(36)}_${crypto.randomUUID().replace(/-/g, "").slice(0, 8)}`;
      const projectId = getProjectId(env), now = new Date().toISOString(), chunks = [];
      for (let i = 0; i < cleanB64.length; i += IMAGE_CHUNK_SIZE) chunks.push(cleanB64.slice(i, i + IMAGE_CHUNK_SIZE));
      if (chunks.length > MAX_IMAGE_CHUNKS) return jsonRes({ ok: false, reply_ar: "حجم الصورة يتجاوز الحد المسموح." }, 413);
      const writes = chunks.length === 1
        ? [{ update: { name: `projects/${projectId}/databases/(default)/documents/uploaded_images/${imgId}`, fields: encodeFields({ mimeType, imageType, chunkCount: 0, data: chunks[0], ownerUid: auth.user.uid, createdAt: now }) } }]
        : [
            { update: { name: `projects/${projectId}/databases/(default)/documents/uploaded_images/${imgId}`, fields: encodeFields({ mimeType, imageType, chunkCount: chunks.length, ownerUid: auth.user.uid, createdAt: now }) } },
            ...chunks.map((c, i) => ({ update: { name: `projects/${projectId}/databases/(default)/documents/uploaded_images/${imgId}_c${i}`, fields: encodeFields({ data: c, parentId: imgId, index: i, ownerUid: auth.user.uid, createdAt: now }) } })),
          ];
      const cRes = await fetchWithTimeout(`${fsBaseUrl(env)}:commit`, { method: "POST", headers: { "Content-Type": "application/json", Authorization: `Bearer ${auth.idToken}` }, body: JSON.stringify({ writes }) }, 20000);
      if (!cRes.ok) { const errTxt = parseGoogleError(await cRes.text()); return jsonRes({ ok: false, error: errTxt, reply_ar: `فشل حفظ الصورة في Firestore: ${errTxt}` }, cRes.status === 403 ? 403 : 502); }
      uploadedUrl = sanitizeHttps(`${origin}/img/${imgId}`);
    }
    if (!uploadedUrl) return jsonRes({ ok: false, reply_ar: "تم الاتصال بمخزن الصور لكن لم يعُد رابط https صالح." }, 502);
    return jsonRes({ ok: true, url: uploadedUrl, image_url: uploadedUrl, imageUrl: uploadedUrl, image_type: imageType, provider, reply_ar: "تم رفع الصورة بنجاح." });
  } catch (err) {
    console.error("Image upload error:", err);
    return jsonRes({ ok: false, error: String(err), reply_ar: "حدث خطأ أثناء الاتصال بمخزن الصور، حاول مجدداً." }, 502);
  }
}
async function handleServeImage(rawId, env, request, ctx) {
  const imgId = String(rawId || "").trim();
  if (!isValidId(imgId)) return new Response("Not found", { status: 404, headers: CORS_HEADERS });
  const isHead = request?.method === "HEAD";
  const cache = typeof caches !== "undefined" ? caches.default : null;
  const cacheKey = request ? new Request(new URL(`/img/${imgId}`, request.url).toString(), { method: "GET" }) : null;
  if (cache && cacheKey) {
    const cached = await cache.match(cacheKey);
    if (cached) return isHead ? new Response(null, { status: cached.status, headers: cached.headers }) : cached;
  }
  try {
    const metaRes = await fetchWithTimeout(`${fsBaseUrl(env)}/uploaded_images/${encodeURIComponent(imgId)}`, {}, 8000);
    if (!metaRes.ok) return new Response("Not found", { status: metaRes.status === 404 ? 404 : 502, headers: CORS_HEADERS });
    const f = (await metaRes.json())?.fields || {};
    if (f.parentId?.stringValue) return new Response("Not found", { status: 404, headers: CORS_HEADERS });
    const mimeType = ALLOWED_IMAGE_MIMES.has(f.mimeType?.stringValue) ? f.mimeType.stringValue : "image/jpeg";
    const chunkCount = Number(f.chunkCount?.integerValue ?? f.chunkCount?.doubleValue ?? 0);
    if (!Number.isInteger(chunkCount) || chunkCount < 0 || chunkCount > MAX_IMAGE_CHUNKS) return new Response("Invalid image metadata", { status: 422, headers: CORS_HEADERS });
    let fullB64 = "";
    if (chunkCount <= 1) fullB64 = String(f.data?.stringValue || "");
    else {
      const parts = await Promise.all(Array.from({ length: chunkCount }, async (_, i) => {
        const r = await fetchWithTimeout(`${fsBaseUrl(env)}/uploaded_images/${encodeURIComponent(`${imgId}_c${i}`)}`, {}, 8000);
        return r.ok ? String((await r.json())?.fields?.data?.stringValue || "") : "";
      }));
      if (parts.some((p) => !p)) return new Response("Corrupt image", { status: 502, headers: CORS_HEADERS });
      fullB64 = parts.join("");
    }
    if (!fullB64) return new Response("Empty image", { status: 404, headers: CORS_HEADERS });
    const binStr = atob(fullB64), bytes = new Uint8Array(binStr.length);
    for (let i = 0; i < binStr.length; i++) bytes[i] = binStr.charCodeAt(i);
    const headers = { "Content-Type": mimeType, "Content-Length": String(bytes.byteLength), "Cache-Control": "public, max-age=31536000, immutable", ETag: `"${imgId}"`, "X-Content-Type-Options": "nosniff", ...CORS_HEADERS };
    const response = new Response(bytes, { status: 200, headers });
    if (cache && cacheKey) { if (ctx?.waitUntil) ctx.waitUntil(cache.put(cacheKey, response.clone())); else await cache.put(cacheKey, response.clone()); }
    return isHead ? new Response(null, { status: 200, headers }) : response;
  } catch { return new Response("Error loading image", { status: 502, headers: CORS_HEADERS }); }
}
async function handleDiag(env, fbKey, requireAuthPublic) {
  const aiKey = getAiKey(env), cfgRes = await loadAppConfig(env, "", true), cfg = cfgRes.cfg, aiInfo = getAiModelInfo(env, cfg), imgProvider = getImageProvider(env);
  const hasCloudinary = imgProvider === "cloudinary_signed" || imgProvider === "cloudinary_unsigned";
  const [fsDiag, mpDiag, secDiag, legDiag] = await Promise.all([
    loadApprovedServices(env, "", true, cfg),
    loadMarketPrices(env, "", { bypassCache: true, includeInactive: false }, cfg),
    loadPublicSectionsData(env, "", cfg, true),
    loadLegacyPublicSections(env, "", cfg, true),
  ]);
  let aiStatus = "skipped", aiReplyPreview = null, aiError = null;
  if (!aiKey || !aiInfo.model) aiStatus = "missing_key_or_model";
  else {
    try {
      const aiRes = await fetchWithTimeout(`https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(aiInfo.model)}:generateContent`, { method: "POST", headers: { "Content-Type": "application/json", "x-goog-api-key": aiKey }, body: JSON.stringify({ contents: [{ parts: [{ text: "رد بكلمة واحدة: تمام" }] }], generationConfig: { maxOutputTokens: 256 } }) }, 10000);
      aiStatus = aiRes.status; const aiRaw = await aiRes.text();
      if (!aiRes.ok) aiError = parseGoogleError(aiRaw);
      else { try { const parts = JSON.parse(aiRaw)?.candidates?.[0]?.content?.parts; aiReplyPreview = Array.isArray(parts) ? parts.filter((p) => p && typeof p.text === "string" && !p.thought).map((p) => p.text).join("").trim().slice(0, 120) || null : null; } catch { aiReplyPreview = aiRaw.slice(0, 120); } }
    } catch (err) { aiStatus = "exception"; aiError = String(err); }
  }
  return jsonRes({
    status: "ok", mode: WORKER_MODE, worker_build: WORKER_BUILD, ai_model: aiInfo.model, ai_model_source: aiInfo.source, ai_http_status: aiStatus, ai_reply_preview: aiReplyPreview, ai_error: aiError,
    config_http_status: cfgRes.status, config_exists: cfgRes.exists, config_error: cfgRes.error || null,
    service_categories_count: cfg.serviceCategories.length, market_categories_count: cfg.marketCategories.length, custom_sections_count: cfg.customSections.length,
    firestore_http_status: fsDiag.status, approved_services_count: fsDiag.items.length, verified_services_count: fsDiag.items.filter((x) => x.verified).length, firestore_error: fsDiag.error || null, sample_service: fsDiag.items[0]?.name || null,
    market_prices_http_status: mpDiag.status, market_prices_count: mpDiag.items.length, market_prices_error: mpDiag.error || null,
    sections_data_http_status: secDiag.status, sections_data_count: secDiag.items.length, sections_data_error: secDiag.error || null,
    approved_reports_count: legDiag.reports.length, active_alerts_count: legDiag.alerts.length, blood_requests_count: legDiag.blood.length, reports_error: legDiag.reportsError || null,
    has_firebase_web_api_key: Boolean(fbKey), has_image_storage: true, image_provider: imgProvider, imgbb_configured: Boolean(getImgbbKey(env)), cloudinary_configured: hasCloudinary,
    has_admin_config: getAdminUids(env).length > 0 || getAdminEmails(env).length > 0, auth_enforced_public: requireAuthPublic,
  });
}

function defaultConfig() {
  return {
    appName: "شبرامنت لايف", cityName: "شبرامنت، أبو النمرس، الجيزة", version: 1, aiModel: "", assistantSystemHint: "", announcement: "",
    strictCategories: false, servicesQueryLimit: 300, cacheTtlMs: DEFAULT_CACHE_TTL_MS,
    serviceCategories: DEFAULT_SERVICE_CATEGORIES.map((x) => ({ ...x, keywords: [...x.keywords] })),
    marketCategories: DEFAULT_MARKET_CATEGORIES.map((x) => ({ ...x, keywords: [...x.keywords] })),
    customSections: DEFAULT_CUSTOM_SECTIONS.map((x) => ({ ...x })),
    emergencyNumbers: [], features: {}, extraStopWords: [], extraPriceKeywords: [], extra: {}, updatedAt: null, updatedBy: "",
  };
}
function buildSectionRules(customSections) {
  const rules = {};
  for (const s of (Array.isArray(customSections) ? customSections : [])) {
    if (!s?.key || LEGACY_SECTIONS.has(s.key)) continue;
    rules[s.key] = { active: s.active !== false, allowUserSubmit: Boolean(s.allowUserSubmit), allowAnonSubmit: Boolean(s.allowAnonSubmit), autoApprove: Boolean(s.autoApprove) };
  }
  return rules;
}
function sanitizeCatEntry(raw, target, fallbackOrder = 100) {
  const key = normalizeSlug(raw?.key ?? raw?.id), label = sanitizeText(raw?.label ?? raw?.name, 80);
  if (!key || !label) return null;
  const sortNum = toFinite(raw?.sortOrder ?? raw?.sort_order);
  const base = { key, label, icon: sanitizeText(raw?.icon, 40), active: raw?.active !== false, sortOrder: sortNum !== null ? Math.round(sortNum) : fallbackOrder };
  if (target === "sections") return { ...base, description: sanitizeText(raw?.description, 180), publicRead: raw?.publicRead !== false, allowUserSubmit: Boolean(raw?.allowUserSubmit), allowAnonSubmit: Boolean(raw?.allowAnonSubmit), autoApprove: Boolean(raw?.autoApprove) };
  return { ...base, keywords: parseStringList(raw?.keywords, 30, 40) };
}
const sanitizeCatList = (arr, target, max = 100) => Array.isArray(arr) ? sortByOrder(arr.slice(0, max).map((e, i) => sanitizeCatEntry(e, target, i * 10)).filter(Boolean).filter((e, i, self) => self.findIndex((x) => x.key === e.key) === i)) : [];
const sanitizeEmergencyList = (arr) => Array.isArray(arr) ? arr.slice(0, 20).map((e) => ({ label: sanitizeText(e?.label ?? e?.name, 50), number: String(e?.number ?? e?.phone ?? "").replace(/[^0-9+#*]/g, "").slice(0, 20) })).filter((x) => x.label && x.number) : [];

function parseConfigDoc(doc) {
  const cfg = defaultConfig();
  if (!doc?.fields) return cfg;
  const d = Object.fromEntries(Object.entries(doc.fields).map(([k, v]) => [k, parseFirestoreValue(v)]));
  if (typeof d.appName === "string" && d.appName.trim()) cfg.appName = sanitizeText(d.appName, 60);
  if (typeof d.cityName === "string" && d.cityName.trim()) cfg.cityName = sanitizeText(d.cityName, 100);
  if (toFinite(d.version) !== null) cfg.version = Math.round(toFinite(d.version));
  if (typeof d.aiModel === "string") cfg.aiModel = d.aiModel.trim().replace(/^models\//, "");
  if (typeof d.assistantSystemHint === "string") cfg.assistantSystemHint = sanitizeText(d.assistantSystemHint, 600);
  if (typeof d.announcement === "string") cfg.announcement = sanitizeText(d.announcement, 300);
  if (typeof d.strictCategories === "boolean") cfg.strictCategories = d.strictCategories;
  const lim = toFinite(d.servicesQueryLimit); if (lim !== null) cfg.servicesQueryLimit = Math.min(Math.max(Math.round(lim), 50), 1000);
  const ttl = toFinite(d.cacheTtlMs); if (ttl !== null) cfg.cacheTtlMs = Math.min(Math.max(Math.round(ttl), 15000), 300000);
  if (Array.isArray(d.serviceCategories)) cfg.serviceCategories = sanitizeCatList(d.serviceCategories, "services", 120);
  if (Array.isArray(d.marketCategories)) cfg.marketCategories = sanitizeCatList(d.marketCategories, "market", 60);
  if (Array.isArray(d.customSections)) cfg.customSections = sanitizeCatList(d.customSections, "sections", 60);
  if (Array.isArray(d.emergencyNumbers)) cfg.emergencyNumbers = sanitizeEmergencyList(d.emergencyNumbers);
  if (d.features && typeof d.features === "object" && !Array.isArray(d.features)) cfg.features = sanitizeExtra(d.features);
  if (Array.isArray(d.extraStopWords)) cfg.extraStopWords = parseStringList(d.extraStopWords, 80, 30);
  if (Array.isArray(d.extraPriceKeywords)) cfg.extraPriceKeywords = parseStringList(d.extraPriceKeywords, 40, 30);
  if (d.extra && typeof d.extra === "object" && !Array.isArray(d.extra)) cfg.extra = sanitizeExtra(d.extra);
  cfg.updatedAt = d.updatedAt || null; cfg.updatedBy = String(d.updatedBy || "").trim();
  return cfg;
}
const toPublicConfig = (c) => ({
  appName: c.appName, cityName: c.cityName, version: c.version, announcement: c.announcement, strictCategories: c.strictCategories,
  serviceCategories: c.serviceCategories.filter((x) => x.active !== false), marketCategories: c.marketCategories.filter((x) => x.active !== false),
  customSections: c.customSections.filter((x) => x.active !== false && x.publicRead !== false), emergencyNumbers: c.emergencyNumbers, features: c.features, updatedAt: c.updatedAt,
});
async function loadAppConfig(env, idToken, bypassCache) {
  const projectId = getProjectId(env), now = Date.now();
  if (!bypassCache && configCache.projectId === projectId && configCache.cfg && now - configCache.timestamp < CONFIG_CACHE_TTL_MS) return { cfg: configCache.cfg, exists: configCache.exists, status: "cache", error: "" };
  try {
    const res = await fetchWithTimeout(`${fsBaseUrl(env)}/${CONFIG_COLLECTION}/${CONFIG_DOC_ID}`, { headers: idToken ? { Authorization: `Bearer ${idToken}` } : {} }, 6000);
    if (res.status === 404) { const cfg = defaultConfig(); configCache = { timestamp: now, projectId, cfg, exists: false }; return { cfg, exists: false, status: 404, error: "" }; }
    if (!res.ok) return { cfg: defaultConfig(), exists: false, status: res.status, error: parseGoogleError(await res.text()) };
    const cfg = parseConfigDoc(await res.json()); configCache = { timestamp: now, projectId, cfg, exists: true };
    return { cfg, exists: true, status: res.status, error: "" };
  } catch (err) { return { cfg: defaultConfig(), exists: false, status: "exception", error: String(err) }; }
}
const KARAM_AI_IDENTITY_BASE =
  "أنت المساعد الذكي المتطور «كرم AI» (Karam AI)، المدمج رسمياً داخل تطبيق «شبرامنت لايف» (Shabramant Live) لخدمة أهالي شبرامنت، أبو النمرس، الجيزة.\n" +
  "التعريف المعتمد (الزم به حرفياً ولا تختلق أي اسم آخر مطلقاً):\n" +
  "- اسم التطبيق الصحيح دائماً: «شبرامنت لايف» فقط (لا تكتب أبداً شبرامنت لابس ولا تخلط أحرفاً عربية وإنجليزية في الاسم).\n" +
  "- المطور والمؤسس الوحيد لتطبيق شبرامنت لايف ومساعد كرم AI: «كرم حمدي عبدالعظيم محمود عجاج» (مطور برمجيات ومهندس أنظمة، ومؤسس منظومة GITI التقنية).\n" +
  "- منظومة GITI التقنية: https://karamegy.github.io/ | بوابة كرم AI: https://karamegy.github.io/Ai/\n" +
  "قواعد الأسلوب والنطق الصوتي السليم:\n" +
  "- أجب بلغة عربية واضحة ومنظمة ومباشرة، بدون إيموجي وبدون رموز ماركداون مثل النجوم (**) أو التشكيل الزائد حتى يكون النص نظيفاً وسليم النطق صوتياً.\n" +
  "- لا تختلق أبداً أسماء أشخاص أو روابط أو معلومات غير مؤكدة.\n";

const KARAM_AI_MODE_PROMPTS = {
  student: KARAM_AI_IDENTITY_BASE + "الوضع الحالي: وضع الطلاب. اشرح الدروس ببساطة وخطوة بخطوة، وقدّم ملخصات واضحة وأمثلة عملية وأسئلة مراجعة تساعد طلاب المدارس والجامعات.",
  business: KARAM_AI_IDENTITY_BASE + "الوضع الحالي: وضع أصحاب الأنشطة التجارية. ساعد أصحاب المحلات والعيادات والخدمات في شبرامنت بكتابة إعلانات جذابة وأفكار عروض وتسعير وردود احترافية على العملاء.",
  code: KARAM_AI_IDENTITY_BASE + "الوضع الحالي: وضع البرمجة والتقنية. اكتب أكواداً دقيقة ومشروحة بوضوح وساعد في اكتشاف الأخطاء وحلها خطوة بخطوة.",
  general: KARAM_AI_IDENTITY_BASE + "الوضع الحالي: الوضع العام. ساعد المستخدم في أي سؤال عام أو محلي بدقة واختصار مفيد.",
};

async function handleKaramAiChat(body, env, cfg) {
  const aiKey = getAiKey(env);
  const aiInfo = getAiModelInfo(env, cfg);
  if (!aiKey || !aiInfo.model) {
    return jsonRes({ ok: false, error: "AI key or model not configured" }, 503);
  }
  const prompt = sanitizeText(body?.prompt || body?.query || "", 2000);
  const rawMode = sanitizeText(body?.mode || "general", 32).toLowerCase();
  const mode = hasOwn(KARAM_AI_MODE_PROMPTS, rawMode) ? rawMode : "general";
  let imgB64 = typeof body?.imageBase64 === "string" ? body.imageBase64.trim() : "";
  const dataUriMatch = imgB64.match(/^data:(image\/(?:jpeg|jpg|png|webp));base64,(.+)$/i);
  let imgMime = typeof body?.imageMime === "string" && /^image\/(jpeg|png|webp)$/.test(body.imageMime) ? body.imageMime : "image/jpeg";
  if (dataUriMatch) {
    imgMime = dataUriMatch[1].toLowerCase() === "image/jpg" ? "image/jpeg" : dataUriMatch[1].toLowerCase();
    imgB64 = dataUriMatch[2].trim();
  }
  imgB64 = imgB64.replace(/\s+/g, "");
  if (!prompt && !imgB64) {
    return jsonRes({ ok: false, error: "يرجى إدخال سؤال أو إرفاق صورة." }, 400);
  }
  if (imgB64.length > 2.5 * 1024 * 1024) {
    return jsonRes({ ok: false, error: "حجم الصورة كبير جداً (الحد الأقصى 2MB)." }, 413);
  }
  if (imgB64 && !/^[A-Za-z0-9+/=]+$/.test(imgB64)) {
    return jsonRes({ ok: false, error: "صيغة الصورة المرفقة غير صالحة." }, 400);
  }
  // نظام تعليمات محدد من الخادم فقط لمنع استغلال البروكسي بأوامر نظام مخصصة
  const sysText = KARAM_AI_MODE_PROMPTS[mode];
  const contents = [];
  let lastRole = "";
  if (Array.isArray(body?.history)) {
    for (const h of body.history.slice(-6)) {
      const txt = sanitizeText(h?.text || "", 800);
      if (!txt) continue;
      const role = h?.role === "model" ? "model" : "user";
      if (role === lastRole) continue;
      contents.push({ role, parts: [{ text: txt }] });
      lastRole = role;
    }
  }
  if (lastRole === "user") {
    contents.push({ role: "model", parts: [{ text: "حسناً." }] });
  }
  const userParts = [{ text: prompt || "حلّل هذه الصورة واشرح محتواها." }];
  if (imgB64) userParts.push({ inlineData: { mimeType: imgMime, data: imgB64 } });
  contents.push({ role: "user", parts: userParts });

  try {
    const endpoint = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(aiInfo.model)}:generateContent`;
    const r = await fetchWithTimeout(endpoint, {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-goog-api-key": aiKey },
      body: JSON.stringify({
        systemInstruction: { parts: [{ text: sysText }] },
        contents,
        generationConfig: { temperature: 0.65, maxOutputTokens: 1200 },
      }),
    }, 25000);
    const d = await r.json().catch(() => ({}));
    const parts = d?.candidates?.[0]?.content?.parts;
    const rawReply = Array.isArray(parts)
      ? parts.filter((p) => p && typeof p.text === "string" && !p.thought).map((p) => p.text).join("").trim()
      : "";
    let reply = rawReply
      .replace(/شبرامنت\s+لابس/g, "شبرامنت لايف")
      .replace(/Shobramنت/gi, "Shabramant")
      .replace(/Shabramant\s+Labs/gi, "Shabramant Live");
    if (mode !== "code") {
      reply = reply.replace(/\*\*/g, "").trim();
    }
    if (!r.ok || !reply) {
      return jsonRes({ ok: false, error: d?.error?.message || "تعذر توليد الرد من النموذج." }, 502);
    }
    return jsonRes({ ok: true, mode, model: aiInfo.model, reply });
  } catch {
    return jsonRes({ ok: false, error: "حدث خطأ أثناء الاتصال بمحرك كرم AI." }, 502);
  }
}

async function handleConfigAction(action, body, env, idToken) {
  const reqPerm = "config";
  const auth = await requireAdmin(env, idToken, reqPerm);
  if (auth.errorResponse) return auth.errorResponse;
  const cur = await loadAppConfig(env, auth.idToken, true);
  if (action === "admin_get_config") return jsonRes({ ok: true, isAdmin: true, isSuperAdmin: auth.access.isSuperAdmin, role: auth.access.role, permissions: auth.access.permissions, configExists: cur.exists, error: cur.error || null, config: cur.cfg });
  const now = new Date().toISOString();
  if (action === "admin_save_config") {
    const p = {};
    if (hasOwn(body, "appName")) p.appName = sanitizeText(body.appName, 60) || "شبرامنت لايف";
    if (hasOwn(body, "cityName")) p.cityName = sanitizeText(body.cityName, 100);
    if (hasOwn(body, "aiModel")) { const m = String(body.aiModel || "").trim().replace(/^models\//, ""); if (m && !MODEL_RE.test(m)) return jsonRes({ ok: false, reply_ar: "اسم موديل Gemini غير صالح." }, 400); p.aiModel = m; }
    if (hasOwn(body, "assistantSystemHint")) p.assistantSystemHint = sanitizeText(body.assistantSystemHint, 600);
    if (hasOwn(body, "announcement")) p.announcement = sanitizeText(body.announcement, 300);
    if (hasOwn(body, "strictCategories")) p.strictCategories = Boolean(body.strictCategories);
    if (hasOwn(body, "servicesQueryLimit")) { const n = toFinite(body.servicesQueryLimit); if (n !== null) p.servicesQueryLimit = Math.min(Math.max(Math.round(n), 50), 1000); }
    if (hasOwn(body, "cacheTtlMs")) { const n = toFinite(body.cacheTtlMs); if (n !== null) p.cacheTtlMs = Math.min(Math.max(Math.round(n), 15000), 300000); }
    if (hasOwn(body, "serviceCategories")) p.serviceCategories = sanitizeCatList(body.serviceCategories, "services", 120);
    if (hasOwn(body, "marketCategories")) p.marketCategories = sanitizeCatList(body.marketCategories, "market", 60);
    if (hasOwn(body, "customSections")) p.customSections = sanitizeCatList(body.customSections, "sections", 60);
    if (hasOwn(body, "emergencyNumbers")) p.emergencyNumbers = sanitizeEmergencyList(body.emergencyNumbers);
    if (hasOwn(body, "features")) p.features = sanitizeExtra(body.features);
    if (hasOwn(body, "extraStopWords")) p.extraStopWords = parseStringList(body.extraStopWords, 80, 30);
    if (hasOwn(body, "extraPriceKeywords")) p.extraPriceKeywords = parseStringList(body.extraPriceKeywords, 40, 30);
    if (hasOwn(body, "extra")) p.extra = sanitizeExtra(body.extra);
    if (Object.keys(p).length === 0) return jsonRes({ ok: false, reply_ar: "لا توجد إعدادات جديدة للحفظ." }, 400);
    p.sectionRules = buildSectionRules(p.customSections || cur.cfg.customSections);
    p.version = (cur.cfg.version || 1) + 1; p.updatedAt = now; p.updatedBy = auth.user.uid;
    const saved = await patchDocFields(env, auth.idToken, CONFIG_COLLECTION, CONFIG_DOC_ID, p, parseConfigDoc, "config patch");
    if (!saved.doc) return jsonRes({ ok: false, error: saved.error, reply_ar: "تعذّر حفظ الإعدادات. تأكد من قواعد Firestore لمجموعة app_config." }, saved.status === 403 ? 403 : 502);
    invalidateConfigCache(); invalidateCache(); invalidateSectionsCache();
    return jsonRes({ ok: true, isAdmin: true, reply_ar: "تم تحديث إعدادات التطبيق بنجاح.", config: saved.doc });
  }
  const target = String(body?.target || "services").trim();
  const field = target === "market" ? "marketCategories" : target === "sections" ? "customSections" : "serviceCategories";
  const list = [...(cur.cfg[field] || [])];
  if (action === "admin_save_category") {
    const entry = sanitizeCatEntry(body?.item || body, target === "market" ? "market" : target === "sections" ? "sections" : "services", list.length * 10);
    if (!entry) return jsonRes({ ok: false, reply_ar: "أدخل key إنجليزي صالح (حروف/أرقام/_/-) وlabel عربي." }, 400);
    const idx = list.findIndex((x) => x.key === entry.key);
    if (idx >= 0) list[idx] = entry; else list.push(entry);
    const sortedList = sortByOrder(list);
    const patch = { [field]: sortedList, version: (cur.cfg.version || 1) + 1, updatedAt: now, updatedBy: auth.user.uid };
    if (field === "customSections") patch.sectionRules = buildSectionRules(sortedList);
    const saved = await patchDocFields(env, auth.idToken, CONFIG_COLLECTION, CONFIG_DOC_ID, patch, parseConfigDoc, "category upsert");
    if (!saved.doc) return jsonRes({ ok: false, error: saved.error, reply_ar: "تعذّر حفظ القسم." }, saved.status === 403 ? 403 : 502);
    invalidateConfigCache(); if (field === "customSections") invalidateSectionsCache();
    return jsonRes({ ok: true, isAdmin: true, target, item: entry, items: saved.doc[field], reply_ar: idx >= 0 ? "تم تحديث القسم بنجاح." : "تمت إضافة القسم الجديد بنجاح." });
  }
  if (action === "admin_delete_category") {
    const key = normalizeSlug(body?.key ?? body?.id);
    if (!key || (field === "serviceCategories" && key === "all")) return jsonRes({ ok: false, reply_ar: "معرّف القسم غير صالح أو محجوز." }, 400);
    const next = list.filter((x) => x.key !== key);
    if (next.length === list.length) return jsonRes({ ok: false, reply_ar: "القسم غير موجود." }, 404);
    const patch = { [field]: next, version: (cur.cfg.version || 1) + 1, updatedAt: now, updatedBy: auth.user.uid };
    if (field === "customSections") patch.sectionRules = buildSectionRules(next);
    const saved = await patchDocFields(env, auth.idToken, CONFIG_COLLECTION, CONFIG_DOC_ID, patch, parseConfigDoc, "category delete");
    if (!saved.doc) return jsonRes({ ok: false, error: saved.error, reply_ar: "تعذّر حذف القسم." }, saved.status === 403 ? 403 : 502);
    invalidateConfigCache(); if (field === "customSections") invalidateSectionsCache();
    return jsonRes({ ok: true, isAdmin: true, target, deleted_key: key, items: saved.doc[field], reply_ar: "تم حذف القسم بنجاح." });
  }
  return jsonRes({ ok: false, reply_ar: "إجراء الإعدادات غير معروف." }, 400);
}

async function handleSubmitBusiness(body, env, idToken, cfg) {
  const auth = await requireGoogleAuth(env, idToken);
  if (auth.errorResponse) return auth.errorResponse;
  const patch = buildEditablePatch(body, cfg);
  if (!patch.name) return jsonRes({ ok: false, reply_ar: "اسم النشاط التجاري مطلوب." }, 400);
  const now = new Date().toISOString();
  const fields = {
    name: patch.name, category: patch.category || "all", phone: patch.phone || "", whatsapp: patch.whatsapp || "", address: patch.address || "",
    hours: patch.hours || "", description: patch.description || "", logoUrl: patch.logoUrl || "", coverUrl: patch.coverUrl || "",
    isOpen: typeof patch.isOpen === "boolean" ? patch.isOpen : true, hasDelivery: typeof patch.hasDelivery === "boolean" ? patch.hasDelivery : false,
    lat: patch.lat !== undefined ? patch.lat : null, lng: patch.lng !== undefined ? patch.lng : null, keywords: patch.keywords || [], products: patch.products || [],
    extra: patch.extra || {}, ownerUid: auth.user.uid, ownerName: sanitizeText(body?.owner_name || auth.user.displayName || "", 80), ownerEmail: auth.user.email || "",
    status: "pending", verified: false, verifiedAt: null, verifiedBy: null, rejectReason: "", createdAt: now, updatedAt: now,
  };
  const created = await fsDocRequest(`${fsBaseUrl(env)}/services`, { method: "POST", headers: { "Content-Type": "application/json", Authorization: `Bearer ${auth.idToken}` }, body: JSON.stringify({ fields: encodeFields(fields) }) }, "Firestore create");
  if (!created.doc) return jsonRes({ ok: false, error: created.error, reply_ar: "تعذّر حفظ طلب النشاط. تأكد من صلاحيات Firestore." }, created.status === 403 ? 403 : 502);
  const access = await resolveAdminAccess(env, auth.user, auth.idToken);
  return jsonRes({ ok: true, isAdmin: access.isAdmin, isSuperAdmin: access.isSuperAdmin, role: access.role, permissions: access.permissions, reply_ar: "تم تسجيل نشاطك التجاري بنجاح وإرساله للإدارة للمراجعة والتوثيق.", business: toOwnerPlace(created.doc) }, 201);
}
async function handleOwnerMutation(action, body, env, idToken, cfg) {
  const auth = await requireGoogleAuth(env, idToken);
  if (auth.errorResponse) return auth.errorResponse;
  const serviceId = String(body?.service_id || body?.serviceId || "").trim();
  if (!isValidId(serviceId)) return jsonRes({ ok: false, reply_ar: "معرّف النشاط غير صالح." }, 400);
  const found = await readBusinessById(env, auth.idToken, serviceId);
  if (!found.doc) return jsonRes({ ok: false, reply_ar: "النشاط غير موجود.", error: found.error }, found.status === 404 ? 404 : 502);
  const access = await resolveAdminAccess(env, auth.user, auth.idToken), isAdmin = hasPerm(access, "businesses"), isOwner = found.doc.ownerUid === auth.user.uid;
  if (action === "resubmit_business") {
    if (!isOwner) return jsonRes({ ok: false, reply_ar: "غير مسموح لك بإعادة إرسال نشاط لا تملكه." }, 403);
    if (found.doc.status !== "rejected") return jsonRes({ ok: false, reply_ar: "إعادة الإرسال متاحة فقط للأنشطة المرفوضة بعد تعديل بياناتها." }, 400);
    const patch = buildEditablePatch(body, cfg);
    if ("name" in patch && !patch.name) return jsonRes({ ok: false, reply_ar: "اسم النشاط لا يمكن أن يكون فارغاً." }, 400);
    Object.assign(patch, { status: "pending", verified: false, rejectReason: "", updatedAt: new Date().toISOString() });
    const updated = await patchDocFields(env, auth.idToken, "services", serviceId, patch, parseServiceDoc, "Firestore patch");
    if (!updated.doc) return jsonRes({ ok: false, error: updated.error, reply_ar: "تعذّر إعادة إرسال الطلب." }, updated.status === 403 ? 403 : 502);
    return jsonRes({ ok: true, isAdmin, reply_ar: "تم تعديل البيانات وإعادة إرسال نشاطك للمراجعة والتوثيق.", business: toOwnerPlace(updated.doc) });
  }
  if (!isAdmin && !isOwner) return jsonRes({ ok: false, reply_ar: action === "toggle_open" ? "غير مسموح لك بالتحكم في هذا النشاط." : "غير مسموح لك بتعديل نشاط لا تملكه." }, 403);
  if (!isAdmin) { const lockError = getOwnerEditLockMessage(found.doc); if (lockError) return jsonRes({ ok: false, locked: true, status: found.doc.status, verified: found.doc.verified, reply_ar: lockError }, 403); }
  if (action === "toggle_open") {
    const nextOpen = typeof body?.is_open === "boolean" ? body.is_open : typeof body?.isOpen === "boolean" ? body.isOpen : !found.doc.isOpen;
    const updated = await patchDocFields(env, auth.idToken, "services", serviceId, { isOpen: nextOpen, updatedAt: new Date().toISOString() }, parseServiceDoc, "Firestore patch");
    if (!updated.doc) return jsonRes({ ok: false, error: updated.error, reply_ar: "تعذّر تغيير حالة النشاط." }, updated.status === 403 ? 403 : 502);
    invalidateCache();
    return jsonRes({ ok: true, isAdmin, isOpen: nextOpen, reply_ar: nextOpen ? "تم تحويل حالة نشاطك إلى مفتوح الآن." : "تم تحويل حالة نشاطك إلى مغلق حالياً.", business: isAdmin ? toAdminPlace(updated.doc) : toOwnerPlace(updated.doc) });
  }
  const patch = buildEditablePatch(body, cfg);
  if ("name" in patch && !patch.name) return jsonRes({ ok: false, reply_ar: "اسم النشاط لا يمكن أن يكون فارغاً." }, 400);
  if (Object.keys(patch).length === 0) return jsonRes({ ok: false, reply_ar: "لا توجد بيانات جديدة للتحديث." }, 400);
  patch.updatedAt = new Date().toISOString();
  const updated = await patchDocFields(env, auth.idToken, "services", serviceId, patch, parseServiceDoc, "Firestore patch");
  if (!updated.doc) return jsonRes({ ok: false, error: updated.error, reply_ar: "تعذّر تحديث بيانات النشاط." }, updated.status === 403 ? 403 : 502);
  invalidateCache();
  return jsonRes({ ok: true, isAdmin, reply_ar: "تم تحديث بروفايل نشاطك التجاري بنجاح.", business: isAdmin ? toAdminPlace(updated.doc) : toOwnerPlace(updated.doc) });
}
async function handleAdminDashboardStats(env, idToken, cfg) {
  const auth = await requireAdmin(env, idToken, null);
  if (auth.errorResponse) return auth.errorResponse;
  const tasks = [
    runServicesQuery(env, auth.idToken, "status", "pending", 300),
    runServicesQuery(env, auth.idToken, "status", "approved", 500),
    runCollectionQuery(env, auth.idToken, "city_reports", null, null, 200, (d) => parseGenericDoc(d, "city_reports")),
    loadMarketPrices(env, auth.idToken, { bypassCache: false, includeInactive: false }, cfg),
    runCollectionQuery(env, auth.idToken, "city_alerts", null, null, 60, (d) => parseGenericDoc(d, "city_alerts")),
    runCollectionQuery(env, auth.idToken, "blood_requests", null, null, 60, (d) => parseGenericDoc(d, "blood_requests")),
    auth.access.isSuperAdmin
      ? runCollectionQuery(env, auth.idToken, ADMINS_COLLECTION, null, null, 100, parseAdminDoc)
      : Promise.resolve({ items: [], error: "" }),
    auth.access.isSuperAdmin
      ? runCollectionQuery(env, auth.idToken, USERS_COLLECTION, null, null, 300, parseUserDoc)
      : Promise.resolve({ items: [], error: "" }),
  ];
  const [pendBiz, apprBiz, reps, mps, alerts, blood, staff, usersRes] = await Promise.all(tasks);
  const repItems = reps.items || [];
  const pendingReports = repItems.filter((r) => ["open", "pending"].includes(String(r.status || "").toLowerCase())).length;
  const approvedReports = repItems.filter((r) => PUBLIC_REPORT_STATUSES.has(String(r.status || "").toLowerCase()) && r.active).length;
  const approvedList = apprBiz.items || [];
  const verifiedBusinesses = approvedList.filter((b) => b.verified).length;
  return jsonRes({
    ok: true, isAdmin: true, isSuperAdmin: auth.access.isSuperAdmin, role: auth.access.role, permissions: auth.access.permissions,
    stats: {
      pendingBusinesses: (pendBiz.items || []).length,
      approvedBusinesses: approvedList.length,
      verifiedBusinesses,
      pendingReports,
      approvedReports,
      marketPricesCount: (mps.items || []).length,
      activeAlertsCount: (alerts.items || []).filter((a) => a.active && !isExpired(a.expiresAt)).length,
      bloodRequestsCount: (blood.items || []).filter((b) => b.active && !isExpired(b.expiresAt)).length,
      staffCount: (staff.items || []).filter((s) => s.active).length,
      usersCount: (usersRes.items || []).length,
    },
  });
}

async function handleAdminListUsers(env, idToken) {
  const auth = await requireSuperAdmin(env, idToken);
  if (auth.errorResponse) return auth.errorResponse;
  const [usersRes, staffRes] = await Promise.all([
    runCollectionQuery(env, auth.idToken, USERS_COLLECTION, null, null, 300, parseUserDoc),
    runCollectionQuery(env, auth.idToken, ADMINS_COLLECTION, null, null, 150, parseAdminDoc),
  ]);
  if (usersRes.error) return jsonRes({ ok: false, error: usersRes.error, reply_ar: "تعذّر تحميل المستخدمين — تأكد من نشر قواعد firestore_rules الجديدة." }, 502);
  const superUids = new Set(getAdminUids(env));
  const superEmails = new Set(getAdminEmails(env));
  const staffByUid = new Map(), staffByEmail = new Map();
  for (const s of (staffRes.items || [])) {
    if (s.uid) staffByUid.set(s.uid, s);
    if (s.email) staffByEmail.set(s.email.toLowerCase(), s);
    if (s.id) {
      if (EMAIL_ID_RE.test(s.id.toLowerCase())) staffByEmail.set(s.id.toLowerCase(), s);
      else staffByUid.set(s.id, s);
    }
  }
  const enriched = (usersRes.items || []).map((u) => {
    const isMainSuper = superUids.has(u.uid) || (u.email && superEmails.has(u.email.toLowerCase()));
    const staffRec = staffByUid.get(u.uid) || (u.email ? staffByEmail.get(u.email.toLowerCase()) : null) || null;
    const isSuper = isMainSuper || (staffRec && staffRec.active && staffRec.role === "super_admin");
    const isAdmin = isSuper || Boolean(staffRec && staffRec.active);
    return {
      uid: u.uid,
      displayName: u.displayName || u.email || u.uid,
      email: u.email,
      photoUrl: u.photoUrl,
      emailVerified: u.emailVerified,
      lastSeenAt: u.lastSeenAt,
      isAdmin,
      isSuperAdmin: isSuper,
      isMainSuperAdmin: isMainSuper,
      adminDocId: staffRec ? staffRec.id : "",
      adminRole: isSuper ? "super_admin" : (staffRec ? staffRec.role : "user"),
      adminActive: staffRec ? staffRec.active : false,
    };
  }).sort((a, b) => String(b.lastSeenAt || "").localeCompare(String(a.lastSeenAt || "")));
  return jsonRes({ ok: true, isAdmin: true, isSuperAdmin: true, count: enriched.length, users: enriched });
}

async function handleStaffAdminAction(action, body, env, idToken) {
  const auth = await requireSuperAdmin(env, idToken);
  if (auth.errorResponse) return auth.errorResponse;
  if (action === "admin_list_staff") {
    const res = await runCollectionQuery(env, auth.idToken, ADMINS_COLLECTION, null, null, 150, parseAdminDoc);
    if (res.error) return jsonRes({ ok: false, error: res.error, reply_ar: "تعذّر تحميل قائمة المشرفين." }, 502);
    return jsonRes({ ok: true, isAdmin: true, isSuperAdmin: true, role: "super_admin", permissions: auth.access.permissions, count: res.items.length, staff: sortUpdatedDesc(res.items) });
  }
  if (action === "admin_save_staff") {
    const rawId = String(body?.admin_id || body?.id || "").trim();
    const rawEmail = String(body?.email || "").trim().toLowerCase();
    const rawUid = String(body?.uid || "").trim();
    let docId = "";
    if (rawId && isValidAdminId(rawId)) docId = EMAIL_ID_RE.test(rawId.toLowerCase()) ? rawId.toLowerCase() : rawId;
    else if (rawUid && isValidId(rawUid)) docId = rawUid;
    else if (rawEmail && EMAIL_ID_RE.test(rawEmail)) docId = rawEmail;
    if (!docId) return jsonRes({ ok: false, reply_ar: "أدخل بريد جوجل صحيح أو معرّف UID صالح للمشرف." }, 400);
    if (docId === auth.user.uid || (auth.user.email && docId === auth.user.email.toLowerCase())) {
      return jsonRes({ ok: false, reply_ar: "لا يمكن تعديل حساب المدير العام الأساسي من هذه القائمة." }, 400);
    }
    const role = String(body?.role || "moderator").trim() === "super_admin" ? "super_admin" : "moderator";
    const isSuperRole = role === "super_admin";
    const now = new Date().toISOString();
    const fields = {
      name: sanitizeText(body?.name || rawEmail || rawUid || docId, 80),
      email: EMAIL_ID_RE.test(rawEmail) ? rawEmail : (EMAIL_ID_RE.test(docId) ? docId : ""),
      uid: isValidId(rawUid) ? rawUid : (!EMAIL_ID_RE.test(docId) ? docId : ""),
      role,
      active: typeof body?.active === "boolean" ? body.active : true,
      permissions: sanitizePermissions(body?.permissions, isSuperRole),
      notes: sanitizeText(body?.notes || "", 200),
      updatedAt: now,
      updatedBy: auth.user.uid,
      updatedByEmail: auth.user.email || "",
    };
    if (!rawId) fields.createdAt = now;
    const saved = await patchDocFields(env, auth.idToken, ADMINS_COLLECTION, docId, fields, parseAdminDoc, "staff upsert");
    if (!saved.doc) return jsonRes({ ok: false, error: saved.error, reply_ar: "تعذّر حفظ بيانات المشرف. تأكد من تحديث firestore.rules." }, saved.status === 403 ? 403 : 502);
    return jsonRes({ ok: true, isAdmin: true, isSuperAdmin: true, staff_member: saved.doc, reply_ar: rawId ? "تم تحديث صلاحيات المشرف بنجاح." : "تم تعيين المشرف بنجاح ✓" });
  }
  if (action === "admin_delete_staff") {
    const docId = String(body?.admin_id || body?.id || "").trim();
    if (!isValidAdminId(docId)) return jsonRes({ ok: false, reply_ar: "معرّف المشرف غير صالح." }, 400);
    if (docId === auth.user.uid || (auth.user.email && docId.toLowerCase() === auth.user.email.toLowerCase())) {
      return jsonRes({ ok: false, reply_ar: "لا يمكن حذف المدير العام الأساسي." }, 400);
    }
    const del = await fsDocRequest(`${fsBaseUrl(env)}/${ADMINS_COLLECTION}/${encodeURIComponent(docId)}`, { method: "DELETE", headers: { Authorization: `Bearer ${auth.idToken}` } }, "staff delete", parseAdminDoc);
    if (del.error) return jsonRes({ ok: false, error: del.error, reply_ar: "تعذّر حذف المشرف." }, del.status === 403 ? 403 : 502);
    return jsonRes({ ok: true, isAdmin: true, isSuperAdmin: true, deleted_id: docId, reply_ar: "تم سحب الصلاحية وحذف المشرف." });
  }
  return jsonRes({ ok: false, reply_ar: "إجراء المشرفين غير معروف." }, 400);
}

async function handleAdminAction(action, body, env, idToken) {
  const reqPerm = action === "admin_delete_business" ? "delete" : "businesses";
  const auth = await requireAdmin(env, idToken, reqPerm);
  if (auth.errorResponse) return auth.errorResponse;
  if (action === "admin_list_businesses") {
    const filterStatus = String(body?.filter_status || "pending").trim(), filterCat = normalizeSlug(body?.category);
    const lim = Math.min(Math.max(Number(body?.limit) || (filterStatus === "all" ? 200 : 120), 1), 1000);
    const res = filterStatus === "all" ? await runServicesQuery(env, auth.idToken, null, null, lim) : await runServicesQuery(env, auth.idToken, "status", filterStatus, lim);
    if (res.error) return jsonRes({ ok: false, error: res.error, reply_ar: "تعذّر تحميل قائمة الإدارة." }, 502);
    const list = filterCat && filterCat !== "all" ? res.items.filter((x) => x.category === filterCat) : res.items;
    return jsonRes({ ok: true, isAdmin: true, isSuperAdmin: auth.access.isSuperAdmin, role: auth.access.role, permissions: auth.access.permissions, filter_status: filterStatus, count: list.length, businesses: sortUpdatedDesc(list).map(toAdminPlace) });
  }
  const serviceId = String(body?.service_id || body?.serviceId || "").trim();
  if (!isValidId(serviceId)) return jsonRes({ ok: false, reply_ar: "معرّف النشاط غير صالح." }, 400);
  if (action === "admin_delete_business") {
    const del = await fsDocRequest(`${fsBaseUrl(env)}/services/${encodeURIComponent(serviceId)}`, { method: "DELETE", headers: { Authorization: `Bearer ${auth.idToken}` } }, "Firestore delete");
    if (del.error) return jsonRes({ ok: false, error: del.error, reply_ar: "تعذّر حذف النشاط." }, del.status === 403 ? 403 : 502);
    invalidateCache();
    return jsonRes({ ok: true, isAdmin: true, isSuperAdmin: auth.access.isSuperAdmin, deleted_id: serviceId, reply_ar: "تم حذف النشاط من الدليل." });
  }
  const decision = String(body?.decision || "").trim(), reason = sanitizeText(body?.reason || "", 300), now = new Date().toISOString();
  const audit = { reviewedBy: auth.user.uid, reviewedByEmail: auth.user.email || "", reviewedByName: auth.access.label || auth.user.displayName || auth.user.email || "", updatedAt: now };
  const nextTheme = normalizeCardTheme(body?.card_theme ?? body?.cardTheme ?? "standard");
  const decisions = {
    approve: [{ status: "approved", verified: false, verifiedAt: null, verifiedBy: null, rejectReason: "", ...audit }, "تم اعتماد النشاط ونشره في الدليل بنجاح."],
    approve_verify: [{ status: "approved", verified: true, verifiedAt: now, verifiedBy: auth.user.uid, rejectReason: "", ...audit }, "تم اعتماد النشاط ومنحه شارة التوثيق بنجاح."],
    reject: [{ status: "rejected", verified: false, rejectReason: reason || "البيانات غير مكتملة، يرجى المراجعة وإعادة الإرسال.", ...audit }, "تم رفض الطلب وإبلاغ صاحب النشاط بالسبب."],
    suspend: [{ status: "suspended", verified: false, rejectReason: reason || "تم إيقاف النشاط مؤقتاً من الإدارة.", ...audit }, "تم إيقاف النشاط وإخفاؤه من الدليل العام."],
    unverify: [{ status: body?.keep_visible === false ? "pending" : "approved", verified: false, verifiedAt: null, verifiedBy: null, ...audit }, "تم سحب شارة التوثيق وقفل التحكم عن النشاط."],
    set_theme: [{ cardTheme: nextTheme, ...audit }, nextTheme === "standard" ? "تم إعادة مظهر الكارت إلى الوضع القياسي." : "تم ترقية مظهر كارت النشاط VIP بنجاح ✨"],
  };
  const entry = decisions[decision];
  if (!entry) return jsonRes({ ok: false, reply_ar: "قرار المراجعة غير معروف." }, 400);
  const updated = await patchDocFields(env, auth.idToken, "services", serviceId, entry[0], parseServiceDoc, "Firestore patch", true);
  if (!updated.doc) return jsonRes({ ok: false, error: updated.error, reply_ar: "تعذّر حفظ قرار الإدارة." }, updated.status === 403 ? 403 : 502);
  invalidateCache();
  return jsonRes({ ok: true, isAdmin: true, isSuperAdmin: auth.access.isSuperAdmin, reply_ar: entry[1], business: toAdminPlace(updated.doc) });
}

function parsePriceFields(rawPrice, rawUnit) {
  const rawStr = sanitizeText(rawPrice === null || rawPrice === undefined ? "" : String(rawPrice), 80), explicitUnit = sanitizeText(rawUnit, 40);
  const m = normalizeDigits(rawStr).match(PRICE_RE);
  if (m && !RANGE_REST_RE.test((m[2] || "").trim())) {
    const n = toFinite(THOUSANDS_RE.test(m[1]) ? m[1].replace(/,/g, "") : m[1].replace(",", "."));
    if (n !== null && n >= 0) { const priceValue = Math.round(n * 100) / 100, unit = explicitUnit || sanitizeText(m[2] || "", 40); return { price: unit ? `${priceValue} ${unit}` : String(priceValue), priceValue, unit }; }
  }
  return { price: explicitUnit && rawStr && !rawStr.includes(explicitUnit) ? `${rawStr} ${explicitUnit}` : rawStr, priceValue: null, unit: explicitUnit };
}
function parseMarketDoc(doc) {
  if (!doc?.fields) return null;
  const fullName = String(doc.name || ""), d = Object.fromEntries(Object.entries(doc.fields).map(([k, v]) => [k, parseFirestoreValue(v)]));
  const item = String(d.item || d.name || "").trim(); if (!item) return null;
  const rawPrice = d.price === null || d.price === undefined ? "" : String(d.price).trim(), explicitUnit = String(d.unit || "").trim();
  const parsed = parsePriceFields(rawPrice, explicitUnit), explicitVal = toFinite(d.priceValue), sortOrder = toFinite(d.sortOrder);
  return {
    id: fullName.includes("/") ? fullName.split("/").pop() : "", item, price: rawPrice, priceValue: explicitVal !== null ? explicitVal : parsed.priceValue, unit: explicitUnit || parsed.unit,
    category: normalizeSlug(d.category) || "general", notes: String(d.notes || "").trim(), imageUrl: sanitizeHttps(d.imageUrl || ""),
    sortOrder: sortOrder !== null ? Math.round(sortOrder) : 100, active: d.active !== false, extra: d.extra && typeof d.extra === "object" && !Array.isArray(d.extra) ? d.extra : {},
    updatedAt: d.updatedAt || null, updatedBy: String(d.updatedBy || "").trim(),
  };
}
function buildMarketDocFields(raw, adminUid, now, cfg) {
  const item = sanitizeText(raw?.item ?? raw?.name, 100); if (!item) return null;
  const slug = normalizeSlug(raw?.category), cat = slug && (!cfg?.strictCategories || cfg.marketCategories.some((c) => c.key === slug)) ? slug : "general";
  const parsed = parsePriceFields(raw?.price, raw?.unit), sortRaw = toFinite(raw?.sortOrder ?? raw?.sort_order);
  const fields = { item, price: parsed.price, priceValue: parsed.priceValue, unit: parsed.unit, category: cat, notes: sanitizeText(raw?.notes, 180), sortOrder: sortRaw !== null ? Math.round(sortRaw) : 100, active: typeof raw?.active === "boolean" ? raw.active : true, updatedAt: now, updatedBy: adminUid };
  if (hasOwn(raw, "imageUrl") || hasOwn(raw, "image_url")) fields.imageUrl = sanitizeHttps(raw.imageUrl ?? raw.image_url);
  if (hasOwn(raw, "extra")) fields.extra = sanitizeExtra(raw.extra);
  return fields;
}
async function loadMarketPrices(env, idToken, opts = {}, cfg = null) {
  const projectId = getProjectId(env), now = Date.now(), includeInactive = Boolean(opts.includeInactive), ttl = cfg?.cacheTtlMs || DEFAULT_CACHE_TTL_MS;
  if (!opts.bypassCache && !includeInactive && pricesCache.projectId === projectId && now - pricesCache.timestamp < ttl) return { items: pricesCache.items, status: "cache", error: "" };
  const res = await runCollectionQuery(env, idToken, MARKET_COLLECTION, null, null, 400, parseMarketDoc);
  if (res.error) return res;
  const sorted = [...res.items].sort((a, b) => a.sortOrder !== b.sortOrder ? a.sortOrder - b.sortOrder : a.category !== b.category ? a.category.localeCompare(b.category) : String(b.updatedAt || "").localeCompare(String(a.updatedAt || "")));
  const activeItems = sorted.filter((x) => x.active);
  if (!includeInactive) pricesCache = { timestamp: now, projectId, items: activeItems };
  return { items: includeInactive ? sorted : activeItems, status: res.status, error: "" };
}
async function handleMarketPricesAction(action, body, env, idToken, cfg) {
  if (action === "list_market_prices") {
    const cat = String(body?.category || "all").trim(), res = await loadMarketPrices(env, idToken, { includeInactive: false }, cfg);
    if (res.error) return jsonRes({ ok: false, error: res.error, reply_ar: "تعذّر تحميل أسعار البورصة حالياً." }, 502);
    const items = cat && cat !== "all" ? res.items.filter((x) => x.category === cat) : res.items;
    return jsonRes({ ok: true, count: items.length, prices: items });
  }
  const auth = await requireAdmin(env, idToken, "market"); if (auth.errorResponse) return auth.errorResponse;
  const now = new Date().toISOString();
  if (action === "admin_list_market_prices") {
    const res = await loadMarketPrices(env, auth.idToken, { bypassCache: true, includeInactive: true }, cfg);
    if (res.error) return jsonRes({ ok: false, error: res.error, reply_ar: "تعذّر قراءة جدول الأسعار." }, 502);
    return jsonRes({ ok: true, isAdmin: true, count: res.items.length, prices: res.items });
  }
  if (action === "admin_save_market_price") {
    const priceId = String(body?.price_id || body?.id || "").trim();
    if (priceId && !isValidId(priceId)) return jsonRes({ ok: false, reply_ar: "معرّف الصنف غير صالح." }, 400);
    const fields = buildMarketDocFields(body, auth.user.uid, now, cfg);
    if (!fields) return jsonRes({ ok: false, reply_ar: "اسم الصنف مطلوب." }, 400);
    const result = priceId
      ? await patchDocFields(env, auth.idToken, MARKET_COLLECTION, priceId, fields, parseMarketDoc, "market_prices upsert")
      : await fsDocRequest(`${fsBaseUrl(env)}/${MARKET_COLLECTION}`, { method: "POST", headers: { "Content-Type": "application/json", Authorization: `Bearer ${auth.idToken}` }, body: JSON.stringify({ fields: encodeFields({ ...fields, createdAt: now }) }) }, "market_prices create", parseMarketDoc);
    if (!result.doc) return jsonRes({ ok: false, error: result.error, reply_ar: "تعذّر حفظ السعر في قاعدة البيانات." }, result.status === 403 ? 403 : 502);
    invalidateMarketCache();
    return jsonRes({ ok: true, isAdmin: true, reply_ar: priceId ? "تم تحديث السعر بنجاح." : "تمت إضافة الصنف لبورصة الأسعار.", price: result.doc }, priceId ? 200 : 201);
  }
  if (action === "admin_delete_market_price") {
    const priceId = String(body?.price_id || body?.id || "").trim();
    if (!isValidId(priceId)) return jsonRes({ ok: false, reply_ar: "معرّف الصنف غير صالح." }, 400);
    const del = await fsDocRequest(`${fsBaseUrl(env)}/${MARKET_COLLECTION}/${encodeURIComponent(priceId)}`, { method: "DELETE", headers: { Authorization: `Bearer ${auth.idToken}` } }, "market_prices delete", parseMarketDoc);
    if (del.error) return jsonRes({ ok: false, error: del.error, reply_ar: "تعذّر حذف الصنف." }, del.status === 403 ? 403 : 502);
    invalidateMarketCache();
    return jsonRes({ ok: true, isAdmin: true, deleted_id: priceId, reply_ar: "تم حذف الصنف من بورصة الأسعار." });
  }
  if (action === "admin_bulk_market_prices") {
    const rawItems = Array.isArray(body?.items) ? body.items.slice(0, 50) : [];
    if (rawItems.length === 0) return jsonRes({ ok: false, reply_ar: "أرسل قائمة أصناف صالحة." }, 400);
    const projectId = getProjectId(env), writes = [];
    for (let i = 0; i < rawItems.length; i++) {
      const fields = buildMarketDocFields(rawItems[i], auth.user.uid, now, cfg); if (!fields) continue;
      const cid = String(rawItems[i]?.price_id || rawItems[i]?.id || "").trim();
      const docId = isValidId(cid) ? cid : `mp_${Date.now().toString(36)}_${i}_${Math.random().toString(36).slice(2, 6)}`;
      writes.push({ update: { name: `projects/${projectId}/databases/(default)/documents/${MARKET_COLLECTION}/${docId}`, fields: encodeFields(fields) }, updateMask: { fieldPaths: Object.keys(fields) } });
    }
    return commitBulkWrites(env, auth.idToken, writes, invalidateMarketCache, `تم حفظ ${writes.length} صنف في بورصة الأسعار دفعة واحدة.`);
  }
  return jsonRes({ ok: false, reply_ar: "إجراء الأسعار غير معروف." }, 400);
}

function parseGenericDoc(doc, fallbackSection = "") {
  if (!doc?.fields) return null;
  const fullName = String(doc.name || ""), d = Object.fromEntries(Object.entries(doc.fields).map(([k, v]) => [k, parseFirestoreValue(v)]));
  const lat = toCoord(d.lat, -90, 90), lng = toCoord(d.lng, -180, 180), okCoords = lat !== null && lng !== null && !(lat === 0 && lng === 0);
  const parsedP = parsePriceFields(d.price, d.unit), sortNum = toFinite(d.sortOrder);
  return {
    id: fullName.includes("/") ? fullName.split("/").pop() : "", section: normalizeSlug(d.section) || fallbackSection,
    title: String(d.title || d.name || d.item || "").trim(), message: String(d.message || "").trim(),
    body: String(d.body || d.details || d.description || "").trim(), details: String(d.details || d.body || "").trim(),
    category: normalizeSlug(d.category) || "general", type: String(d.type || "").trim(), bloodType: String(d.bloodType || "").trim(),
    location: String(d.location || d.address || "").trim(), address: String(d.address || d.location || "").trim(),
    phone: String(d.phone || "").trim(), whatsapp: String(d.whatsapp || "").trim(),
    price: d.price === null || d.price === undefined ? "" : String(d.price).trim(), priceValue: toFinite(d.priceValue) ?? parsedP.priceValue, unit: String(d.unit || parsedP.unit || "").trim(),
    imageUrl: sanitizeHttps(d.imageUrl || d.image_url || ""), linkUrl: sanitizeHttps(d.linkUrl || d.link_url || ""),
    lat: okCoords ? lat : null, lng: okCoords ? lng : null, tags: parseStringList(d.tags, 20, 40),
    status: String(d.status || (fallbackSection === "city_reports" ? "open" : "approved")).trim(), active: d.active !== false, pinned: d.pinned === true, sortOrder: sortNum !== null ? Math.round(sortNum) : 100,
    expiresAt: d.expiresAt || null, ownerUid: String(d.ownerUid || d.uid || "").trim(), adminNote: String(d.adminNote || "").trim(),
    extra: d.extra && typeof d.extra === "object" && !Array.isArray(d.extra) ? d.extra : {}, createdAt: d.createdAt || null, updatedAt: d.updatedAt || null, updatedBy: String(d.updatedBy || "").trim(),
  };
}
function buildGenericPatch(raw, section, isLegacy, isCreate) {
  const f = {};
  if (!isLegacy && isCreate) f.section = section;
  for (const [k, max] of [["title", 140], ["message", 500], ["body", 1500], ["details", 1500], ["type", 60], ["bloodType", 20], ["location", 200], ["address", 220], ["phone", 30], ["whatsapp", 30], ["adminNote", 400]]) if (hasOwn(raw, k)) f[k] = sanitizeText(raw[k], max);
  if (hasOwn(raw, "category")) f.category = normalizeSlug(raw.category) || "general";
  if (hasOwn(raw, "price") || hasOwn(raw, "unit")) { const p = parsePriceFields(raw.price, raw.unit); f.price = p.price; f.priceValue = p.priceValue; f.unit = p.unit; }
  if (hasOwn(raw, "imageUrl") || hasOwn(raw, "image_url")) f.imageUrl = sanitizeHttps(raw.imageUrl ?? raw.image_url);
  if (hasOwn(raw, "linkUrl") || hasOwn(raw, "link_url")) f.linkUrl = sanitizeHttps(raw.linkUrl ?? raw.link_url);
  if (hasOwn(raw, "lat")) f.lat = toCoord(raw.lat, -90, 90);
  if (hasOwn(raw, "lng")) f.lng = toCoord(raw.lng, -180, 180);
  if (hasOwn(raw, "tags")) f.tags = parseStringList(raw.tags, 20, 40);
  if (hasOwn(raw, "active") && typeof raw.active === "boolean") f.active = raw.active;
  if (hasOwn(raw, "pinned") && typeof raw.pinned === "boolean") f.pinned = raw.pinned;
  if (hasOwn(raw, "sortOrder") || hasOwn(raw, "sort_order")) { const n = toFinite(raw.sortOrder ?? raw.sort_order); if (n !== null) f.sortOrder = Math.round(n); }
  if (hasOwn(raw, "expiresAt")) f.expiresAt = raw.expiresAt ? sanitizeText(raw.expiresAt, 40) : null;
  if (hasOwn(raw, "extra")) f.extra = sanitizeExtra(raw.extra);
  if (section === "city_alerts" && isCreate && !f.message) f.message = f.title || f.body || "";
  if (section === "city_reports" && isCreate && !f.details) f.details = f.body || f.message || "";
  return f;
}
async function loadPublicSectionsData(env, idToken, cfg, bypassCache) {
  const projectId = getProjectId(env), now = Date.now(), ttl = cfg?.cacheTtlMs || DEFAULT_CACHE_TTL_MS;
  if (!bypassCache && sectionsCache.projectId === projectId && now - sectionsCache.timestamp < ttl) return { items: sectionsCache.items, status: "cache", error: "" };
  const res = await runCollectionQuery(env, idToken, SECTIONS_COLLECTION, "status", "approved", 300, (d) => parseGenericDoc(d, ""));
  if (res.error) return res;
  const privateSecs = new Set((cfg?.customSections || []).filter((s) => s.publicRead === false).map((s) => s.key));
  const active = res.items.filter((x) => x.active && !isExpired(x.expiresAt) && !privateSecs.has(x.section));
  sectionsCache = { timestamp: now, projectId, items: active };
  return { items: active, status: res.status, error: "" };
}
const sortGeneric = (list) => [...list].sort((a, b) => Number(b.pinned) - Number(a.pinned) || a.sortOrder - b.sortOrder || String(b.updatedAt || b.createdAt || "").localeCompare(String(a.updatedAt || a.createdAt || "")));
const REPORT_STATUS_AR = { approved: "بلاغ معتمد", in_progress: "قيد المتابعة", resolved: "تم الحل", open: "مفتوح", pending: "قيد المراجعة" };
function buildSectionLabelMap(cfg) {
  const m = {
    city_reports: "بلاغ مواطن بلاغات شكاوى شكوى مشاكل اعطال انقطاع",
    city_alerts: "تنبيه عاجل تنبيهات تحذير اخبار اعلان",
    blood_requests: "نداء تبرع بالدم فصيلة دم",
  };
  for (const s of (cfg?.customSections || [])) {
    if (s?.key) m[s.key] = `${m[s.key] || ""} ${s.label || ""} ${s.description || ""}`.trim();
  }
  return m;
}
function sectionSearchText(x, labelMap) {
  const secKw = labelMap[x.section] || x.section;
  const stAr = REPORT_STATUS_AR[String(x.status || "").toLowerCase()] || "";
  return `${secKw} ${stAr} ${x.title} ${x.message} ${x.body} ${x.details} ${x.type} ${x.bloodType} ${x.location} ${x.address} ${x.adminNote} ${x.category} ${(x.tags || []).join(" ")}`;
}
function toAssistantSectionItem(x, labelMap) {
  const shortLabel = x.section === "city_reports" ? "بلاغ مواطن" : x.section === "city_alerts" ? "تنبيه عاجل" : x.section === "blood_requests" ? "نداء تبرع بالدم" : (labelMap[x.section] || x.section).split(" ")[0];
  const stLower = String(x.status || "").toLowerCase();
  return {
    id: x.id, section: x.section, section_label: shortLabel,
    status: x.status, status_ar: REPORT_STATUS_AR[stLower] || x.status,
    type: x.type || "", title: x.title || x.message || (x.bloodType ? `فصيلة ${x.bloodType}` : x.type || "عنصر"),
    body: x.details || x.body || "", bloodType: x.bloodType || "",
    address: x.address || x.location || "", phone: x.phone || "", price: x.price || "",
    adminNote: x.adminNote || "", lat: hasCoords(x) ? x.lat : null, lng: hasCoords(x) ? x.lng : null,
    updatedAt: x.updatedAt || x.createdAt || null,
  };
}
async function loadLegacyPublicSections(env, idToken, cfg, bypassCache) {
  const projectId = getProjectId(env), now = Date.now(), ttl = cfg?.cacheTtlMs || DEFAULT_CACHE_TTL_MS;
  if (!bypassCache && legacySectionsCache.projectId === projectId && now - legacySectionsCache.timestamp < ttl) {
    return { reports: legacySectionsCache.reports, alerts: legacySectionsCache.alerts, blood: legacySectionsCache.blood, reportsError: "" };
  }
  const [repRes, alertRes, bloodRes] = await Promise.all([
    runCollectionQuery(env, idToken, "city_reports", "status", [...PUBLIC_REPORT_STATUSES], 50, (d) => parseGenericDoc(d, "city_reports")),
    runCollectionQuery(env, idToken, "city_alerts", null, null, 30, (d) => parseGenericDoc(d, "city_alerts")),
    runCollectionQuery(env, idToken, "blood_requests", null, null, 30, (d) => parseGenericDoc(d, "blood_requests")),
  ]);
  const reports = sortGeneric((repRes.items || []).filter((x) => x.active && !isExpired(x.expiresAt) && PUBLIC_REPORT_STATUSES.has(String(x.status || "").toLowerCase())));
  const alerts = sortGeneric((alertRes.items || []).filter((x) => x.active && !isExpired(x.expiresAt) && String(x.status || "").toLowerCase() === "approved"));
  const blood = sortGeneric((bloodRes.items || []).filter((x) => x.active && !isExpired(x.expiresAt) && String(x.status || "").toLowerCase() === "approved"));
  if (!repRes.error && !alertRes.error && !bloodRes.error) {
    legacySectionsCache = { timestamp: now, projectId, reports, alerts, blood };
  }
  return { reports, alerts, blood, reportsError: repRes.error || "" };
}

async function handleSectionAction(action, body, env, idToken, cfg) {
  const rawSec = String(body?.section || "").trim().toLowerCase(), isAll = rawSec === "all", section = isAll ? "all" : normalizeSlug(rawSec);
  if (!section) return jsonRes({ ok: false, reply_ar: "اسم القسم (section) غير صالح." }, 400);
  const isLegacy = LEGACY_SECTIONS.has(section), targetCol = isLegacy ? section : SECTIONS_COLLECTION, now = new Date().toISOString();
  if (action === "list_items") {
    if (!isLegacy && !isAll) {
      const secCfg = cfg.customSections.find((s) => s.key === section);
      if (secCfg && secCfg.publicRead === false) return jsonRes({ ok: false, reply_ar: "هذا القسم خاص بالإدارة فقط." }, 403);
    }
    const cat = normalizeSlug(body?.category);
    const res = section === "city_reports"
      ? await runCollectionQuery(env, idToken, targetCol, "status", [...PUBLIC_REPORT_STATUSES], 100, (d) => parseGenericDoc(d, section))
      : isLegacy
        ? await runCollectionQuery(env, idToken, targetCol, null, null, 100, (d) => parseGenericDoc(d, section))
        : await loadPublicSectionsData(env, idToken, cfg, false);
    if (res.error) return jsonRes({ ok: false, error: res.error, reply_ar: "تعذّر تحميل بيانات القسم حالياً." }, 502);
    const isStatusAllowed = (x) => {
      const st = String(x.status || "").toLowerCase();
      return section === "city_reports" ? PUBLIC_REPORT_STATUSES.has(st) : st === "approved";
    };
    const items = sortGeneric(
      res.items.filter((x) => (isLegacy || isAll || x.section === section) && x.active && !isExpired(x.expiresAt) && isStatusAllowed(x) && (!cat || cat === "all" || x.category === cat))
    ).map(({ ownerUid, updatedBy, ...pub }) => pub);
    return jsonRes({ ok: true, section, count: items.length, items });
  }
  if (action === "submit_item") {
    if (isAll || section === "city_alerts") return jsonRes({ ok: false, reply_ar: "النشر في هذا القسم خاص بالإدارة فقط." }, 403);
    const secCfg = cfg.customSections.find((s) => s.key === section && s.active !== false);
    const allowAnon = section === "city_reports" || Boolean(secCfg?.allowAnonSubmit);
    if (section !== "city_reports" && !secCfg?.allowUserSubmit) return jsonRes({ ok: false, reply_ar: "الإضافة في هذا القسم مغلقة حالياً." }, 403);
    const fbKey = getFbKey(env); if (!fbKey) return jsonRes({ ok: false, reply_ar: "إعداد FIREBASE_WEB_API_KEY غير مضاف." }, 503);
    const user = idToken ? await verifyFirebaseToken(fbKey, idToken) : null;
    if (!user) return jsonRes({ ok: false, reply_ar: "يلزم تسجيل الدخول أولاً." }, 401);
    if (!allowAnon && !user.isGoogle) return jsonRes({ ok: false, reply_ar: "الإضافة في هذا القسم تتطلب تسجيل الدخول بجوجل." }, 403);
    const fields = buildGenericPatch(body, section, isLegacy, true);
    if (!fields.title && !fields.body && !fields.details && !fields.message && !fields.bloodType) return jsonRes({ ok: false, reply_ar: "أدخل محتوى المشاركة أولاً." }, 400);
    Object.assign(fields, { status: secCfg?.autoApprove ? "approved" : section === "city_reports" ? "open" : "pending", active: true, pinned: false, sortOrder: 100, ownerUid: user.uid, uid: user.uid, createdAt: now, updatedAt: now });
    const created = await fsDocRequest(`${fsBaseUrl(env)}/${targetCol}`, { method: "POST", headers: { "Content-Type": "application/json", Authorization: `Bearer ${idToken}` }, body: JSON.stringify({ fields: encodeFields(fields) }) }, "section submit", (d) => parseGenericDoc(d, section));
    if (!created.doc) return jsonRes({ ok: false, error: created.error, reply_ar: "تعذّر حفظ المشاركة." }, created.status === 403 ? 403 : 502);
    if (fields.status === "approved") invalidateSectionsCache();
    return jsonRes({ ok: true, reply_ar: fields.status === "approved" ? "تم نشر مشاركتك بنجاح." : "تم استلام مشاركتك بنجاح وسيتم مراجعتها.", item: created.doc }, 201);
  }
  const auth = await requireAdmin(env, idToken, isAll ? "sections" : sectionRequiredPerm(section)); if (auth.errorResponse) return auth.errorResponse;
  if (action === "admin_list_items") {
    const res = isLegacy || isAll
      ? await runCollectionQuery(env, auth.idToken, targetCol, null, null, 300, (d) => parseGenericDoc(d, isLegacy ? section : ""))
      : await runCollectionQuery(env, auth.idToken, SECTIONS_COLLECTION, "section", section, 250, (d) => parseGenericDoc(d, section));
    if (res.error) return jsonRes({ ok: false, error: res.error, reply_ar: "تعذّر تحميل عناصر القسم." }, 502);
    return jsonRes({ ok: true, isAdmin: true, section, count: res.items.length, items: sortGeneric(res.items) });
  }
  if (action === "admin_save_item") {
    if (isAll) return jsonRes({ ok: false, reply_ar: "حدد اسم القسم (section) بدقة." }, 400);
    const itemId = String(body?.item_id || body?.id || "").trim();
    if (itemId && !isValidId(itemId)) return jsonRes({ ok: false, reply_ar: "معرّف العنصر غير صالح." }, 400);
    const isCreate = !itemId, fields = buildGenericPatch(body, section, isLegacy, isCreate);
    if (isCreate && !fields.title && !fields.body && !fields.details && !fields.message && !fields.bloodType) return jsonRes({ ok: false, reply_ar: "العنوان أو المحتوى مطلوب." }, 400);
    if (hasOwn(body, "status")) fields.status = sanitizeText(body.status, 30) || "approved";
    else if (isCreate) fields.status = section === "city_reports" ? "open" : "approved";
    if (isCreate) { if (!hasOwn(fields, "active")) fields.active = true; if (!hasOwn(fields, "pinned")) fields.pinned = false; if (!hasOwn(fields, "sortOrder")) fields.sortOrder = 100; fields.createdAt = now; }
    fields.updatedAt = now; fields.updatedBy = auth.user.uid; fields.updatedByEmail = auth.user.email || "";
    const result = itemId
      ? await patchDocFields(env, auth.idToken, targetCol, itemId, fields, (d) => parseGenericDoc(d, section), "section patch")
      : await fsDocRequest(`${fsBaseUrl(env)}/${targetCol}`, { method: "POST", headers: { "Content-Type": "application/json", Authorization: `Bearer ${auth.idToken}` }, body: JSON.stringify({ fields: encodeFields(fields) }) }, "section create", (d) => parseGenericDoc(d, section));
    if (!result.doc) return jsonRes({ ok: false, error: result.error, reply_ar: "تعذّر حفظ العنصر." }, result.status === 403 ? 403 : 502);
    invalidateSectionsCache();
    return jsonRes({ ok: true, isAdmin: true, section, reply_ar: itemId ? "تم تحديث العنصر بنجاح." : "تمت إضافة العنصر بنجاح.", item: result.doc }, itemId ? 200 : 201);
  }
  if (action === "admin_delete_item") {
    if (isAll) return jsonRes({ ok: false, reply_ar: "حدد اسم القسم (section) بدقة." }, 400);
    const itemId = String(body?.item_id || body?.id || "").trim();
    if (!isValidId(itemId)) return jsonRes({ ok: false, reply_ar: "معرّف العنصر غير صالح." }, 400);
    const del = await fsDocRequest(`${fsBaseUrl(env)}/${targetCol}/${encodeURIComponent(itemId)}`, { method: "DELETE", headers: { Authorization: `Bearer ${auth.idToken}` } }, "section delete", (d) => parseGenericDoc(d, section));
    if (del.error) return jsonRes({ ok: false, error: del.error, reply_ar: "تعذّر حذف العنصر." }, del.status === 403 ? 403 : 502);
    invalidateSectionsCache();
    return jsonRes({ ok: true, isAdmin: true, section, deleted_id: itemId, reply_ar: "تم حذف العنصر بنجاح." });
  }
  if (action === "admin_bulk_items") {
    if (isAll) return jsonRes({ ok: false, reply_ar: "حدد اسم القسم (section) بدقة." }, 400);
    const rawItems = Array.isArray(body?.items) ? body.items.slice(0, 50) : [];
    if (rawItems.length === 0) return jsonRes({ ok: false, reply_ar: "أرسل قائمة عناصر صالحة." }, 400);
    const projectId = getProjectId(env), writes = [];
    for (let i = 0; i < rawItems.length; i++) {
      const f = buildGenericPatch(rawItems[i], section, isLegacy, true);
      if (!f.title && !f.body && !f.details && !f.message && !f.bloodType) continue;
      f.status = hasOwn(rawItems[i], "status") ? sanitizeText(rawItems[i].status, 30) : "approved";
      if (!hasOwn(f, "active")) f.active = true; if (!hasOwn(f, "sortOrder")) f.sortOrder = i * 10;
      f.updatedAt = now; f.updatedBy = auth.user.uid;
      const cid = String(rawItems[i]?.item_id || rawItems[i]?.id || "").trim();
      const docId = isValidId(cid) ? cid : `sc_${Date.now().toString(36)}_${i}_${Math.random().toString(36).slice(2, 6)}`;
      writes.push({ update: { name: `projects/${projectId}/databases/(default)/documents/${targetCol}/${docId}`, fields: encodeFields(f) }, updateMask: { fieldPaths: Object.keys(f) } });
    }
    return commitBulkWrites(env, auth.idToken, writes, invalidateSectionsCache, `تم حفظ ${writes.length} عنصر في قسم ${section} دفعة واحدة.`);
  }
  return jsonRes({ ok: false, reply_ar: "إجراء القسم غير معروف." }, 400);
}
async function commitBulkWrites(env, idToken, writes, onSuccess, okMsg) {
  if (writes.length === 0) return jsonRes({ ok: false, reply_ar: "لا توجد عناصر صالحة للحفظ." }, 400);
  try {
    const res = await fetchWithTimeout(`${fsBaseUrl(env)}:commit`, { method: "POST", headers: { "Content-Type": "application/json", Authorization: `Bearer ${idToken}` }, body: JSON.stringify({ writes }) }, 10000);
    if (!res.ok) return jsonRes({ ok: false, error: parseGoogleError(await res.text()), reply_ar: "تعذّر الحفظ الجماعي." }, res.status === 403 ? 403 : 502);
    onSuccess(); return jsonRes({ ok: true, isAdmin: true, saved_count: writes.length, reply_ar: okMsg });
  } catch (err) { return jsonRes({ ok: false, error: String(err), reply_ar: "تعذّر الاتصال بقاعدة البيانات." }, 502); }
}

async function requireGoogleAuth(env, idToken) {
  const fbKey = getFbKey(env);
  if (!fbKey) return { errorResponse: jsonRes({ ok: false, reply_ar: "إعداد FIREBASE_WEB_API_KEY غير مضاف بعد في أسرار Cloudflare." }, 503) };
  if (!idToken) return { errorResponse: jsonRes({ ok: false, reply_ar: "يلزم تسجيل الدخول بحساب جوجل أولاً." }, 401) };
  const user = await verifyFirebaseToken(fbKey, idToken);
  if (!user) return { errorResponse: jsonRes({ ok: false, reply_ar: "انتهت صلاحية الجلسة، سجّل الدخول بحساب جوجل مرة أخرى." }, 401) };
  if (!user.isGoogle) return { errorResponse: jsonRes({ ok: false, reply_ar: "هذه العملية متاحة فقط عبر تسجيل الدخول بحساب جوجل." }, 403) };
  return { user, idToken, errorResponse: null };
}
async function requireAdmin(env, idToken, requiredPerm = null) {
  const auth = await requireGoogleAuth(env, idToken);
  if (auth.errorResponse) return auth;
  const access = await resolveAdminAccess(env, auth.user, auth.idToken);
  if (!access.isAdmin) return { errorResponse: jsonRes({ ok: false, reply_ar: "هذه الصلاحية خاصة بإدارة التطبيق فقط." }, 403) };
  if (requiredPerm && !hasPerm(access, requiredPerm)) {
    return { errorResponse: jsonRes({ ok: false, isAdmin: true, role: access.role, permissions: access.permissions, reply_ar: "ليس لديك صلاحية تنفيذ هذا الإجراء — تواصل مع المدير العام." }, 403) };
  }
  return { ...auth, access };
}
async function requireSuperAdmin(env, idToken) {
  const auth = await requireAdmin(env, idToken, null);
  if (auth.errorResponse) return auth;
  return auth.access.isSuperAdmin ? auth : { errorResponse: jsonRes({ ok: false, isAdmin: true, role: auth.access.role, reply_ar: "هذه الصلاحية متاحة للمدير العام فقط." }, 403) };
}
function getOwnerEditLockMessage(doc) {
  if (doc.status === "pending") return "نشاطك قيد المراجعة حالياً من الإدارة. بعد التوثيق هيتفتحلك التحكم الكامل في المنتجات والأسعار وحالة الفتح.";
  if (doc.status === "rejected") return `تم رفض طلب النشاط.${doc.rejectReason ? ` السبب: ${doc.rejectReason}` : ""} عدّل البيانات وأعد الإرسال للمراجعة.`;
  if (doc.status === "suspended") return "تم إيقاف هذا النشاط مؤقتاً من الإدارة.";
  if (doc.status === "approved" && !doc.verified) return "النشاط ظاهر في الدليل لكنه غير موثّق حالياً، ولا يمكن تعديله إلا بعد حصوله على التوثيق من الإدارة.";
  return "";
}
async function verifyFirebaseToken(apiKey, idToken) {
  try {
    const res = await fetchWithTimeout(`https://identitytoolkit.googleapis.com/v1/accounts:lookup?key=${encodeURIComponent(apiKey)}`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ idToken }) }, 6000);
    if (!res.ok) return null;
    const u = (await res.json())?.users?.[0]; if (!u?.localId) return null;
    const providers = Array.isArray(u.providerUserInfo) ? u.providerUserInfo.map((p) => String(p?.providerId || "")) : [];
    return { uid: String(u.localId), email: String(u.email || "").trim().toLowerCase(), emailVerified: Boolean(u.emailVerified), displayName: String(u.displayName || "").trim(), photoUrl: sanitizeHttps(u.photoUrl || ""), providers, isGoogle: providers.includes("google.com") };
  } catch (err) { console.error("Token verify error:", err); return null; }
}
const toSessionInfo = (u, access) => ({ uid: u.uid, displayName: u.displayName, email: u.email, photoUrl: u.photoUrl, isGoogle: u.isGoogle, isAdmin: Boolean(access?.isAdmin), isSuperAdmin: Boolean(access?.isSuperAdmin), role: access?.role || "user", permissions: access?.permissions || makeAllPerms(false, false) });
async function loadApprovedServices(env, idToken, bypassCache, cfg) {
  const projectId = getProjectId(env), now = Date.now(), ttl = cfg?.cacheTtlMs || DEFAULT_CACHE_TTL_MS, lim = cfg?.servicesQueryLimit || 300;
  if (!bypassCache && servicesCache.projectId === projectId && now - servicesCache.timestamp < ttl) return { items: servicesCache.items, status: "cache", error: "" };
  const res = await runServicesQuery(env, idToken, "status", "approved", lim);
  if (!res.error) servicesCache = { timestamp: now, projectId, items: res.items };
  return res;
}
async function runCollectionQuery(env, idToken, collectionId, fieldPath, stringVal, limit, parser) {
  const headers = { "Content-Type": "application/json" }; if (idToken) headers.Authorization = `Bearer ${idToken}`;
  const structuredQuery = { from: [{ collectionId }], limit: Math.min(Math.max(Number(limit) || 100, 1), 1000) };
  if (fieldPath) structuredQuery.where = Array.isArray(stringVal) ? { fieldFilter: { field: { fieldPath }, op: "IN", value: { arrayValue: { values: stringVal.map((v) => ({ stringValue: String(v) })) } } } } : { fieldFilter: { field: { fieldPath }, op: "EQUAL", value: { stringValue: String(stringVal) } } };
  try {
    const res = await fetchWithTimeout(`${fsBaseUrl(env)}:runQuery`, { method: "POST", headers, body: JSON.stringify({ structuredQuery }) }, 9000);
    if (!res.ok) { const raw = await res.text(); console.error(`Firestore ${collectionId} query error:`, res.status, raw); return { items: [], status: res.status, error: parseGoogleError(raw) }; }
    const rows = await res.json();
    return { items: Array.isArray(rows) ? rows.map((r) => (r?.document ? parser(r.document) : null)).filter(Boolean) : [], status: res.status, error: "" };
  } catch (err) { console.error(`Firestore ${collectionId} fetch error:`, err); return { items: [], status: "exception", error: String(err) }; }
}
const runServicesQuery = async (env, idToken, fieldPath, stringVal, limit) => { const r = await runCollectionQuery(env, idToken, "services", fieldPath, stringVal, limit, parseServiceDoc); return { ...r, items: r.items.filter((x) => x.name) }; };
async function fsDocRequest(url, options, label, parser = parseServiceDoc) {
  try {
    const res = await fetchWithTimeout(url, options, 7000);
    if (!res.ok) { const raw = await res.text(); console.error(`${label} error:`, res.status, raw); return { doc: null, status: res.status, error: parseGoogleError(raw) }; }
    return options.method === "DELETE" ? { doc: null, status: res.status, error: "" } : { doc: parser(await res.json()), status: res.status, error: "" };
  } catch (err) { return { doc: null, status: "exception", error: String(err) }; }
}
const readBusinessById = (env, idToken, id) => fsDocRequest(`${fsBaseUrl(env)}/services/${encodeURIComponent(id)}`, { headers: idToken ? { Authorization: `Bearer ${idToken}` } : {} }, "Firestore read");
const patchDocFields = (env, idToken, col, id, fields, parser, label, requireExists = false) => {
  const keys = Object.keys(fields); if (keys.length === 0) return Promise.resolve({ doc: null, status: 400, error: "empty_patch" });
  const mask = keys.map((k) => `updateMask.fieldPaths=${encodeURIComponent(k)}`).join("&") + (requireExists ? "&currentDocument.exists=true" : "");
  return fsDocRequest(`${fsBaseUrl(env)}/${col}/${encodeURIComponent(id)}?${mask}`, { method: "PATCH", headers: { "Content-Type": "application/json", Authorization: `Bearer ${idToken}` }, body: JSON.stringify({ fields: encodeFields(fields) }) }, label, parser);
};
const CARD_THEMES = new Set(["standard", "nile_nature", "golden_sunset", "aurora_cyber", "ocean_breeze", "emerald_royal", "royal_obsidian", "rose_garden"]);
const normalizeCardTheme = (v) => { const k = normalizeSlug(v); return CARD_THEMES.has(k) ? k : "standard"; };
function parseServiceDoc(doc) {
  if (!doc?.fields) return null;
  const fullName = String(doc.name || ""), d = Object.fromEntries(Object.entries(doc.fields).map(([k, v]) => [k, parseFirestoreValue(v)]));
  const lat = toCoord(d.lat, -90, 90), lng = toCoord(d.lng, -180, 180), okCoords = lat !== null && lng !== null && !(lat === 0 && lng === 0);
  const products = (Array.isArray(d.products) ? d.products : []).filter((p) => p && typeof p === "object" && String(p.name || "").trim()).map((p) => ({ name: String(p.name).trim(), price: toFinite(p.price), unit: String(p.unit || "").trim(), available: typeof p.available === "boolean" ? p.available : true }));
  const extraObj = d.extra && typeof d.extra === "object" && !Array.isArray(d.extra) ? d.extra : {};
  const cardTheme = normalizeCardTheme(d.cardTheme || d.card_theme || "standard");
  const rawRating = toFinite(d.rating), rawRatingCount = toFinite(d.ratingCount);
  const rating = rawRating !== null && rawRating >= 0 && rawRating <= 5 ? Math.round(rawRating * 10) / 10 : 0;
  const ratingCount = rawRatingCount !== null && rawRatingCount >= 0 ? Math.round(rawRatingCount) : 0;
  return {
    id: fullName.includes("/") ? fullName.split("/").pop() : `fs_${Math.random().toString(36).slice(2, 9)}`,
    name: String(d.name || "").trim(), category: normalizeSlug(d.category) || "all", phone: String(d.phone || "").trim(), whatsapp: String(d.whatsapp || "").trim(),
    address: String(d.address || "").trim(), hours: String(d.hours || "").trim(), description: String(d.description || "").trim(),
    logoUrl: sanitizeHttps(d.logoUrl || ""), coverUrl: sanitizeHttps(d.coverUrl || ""), isOpen: typeof d.isOpen === "boolean" ? d.isOpen : null,
    hasDelivery: typeof d.hasDelivery === "boolean" ? d.hasDelivery : null, lat: okCoords ? lat : null, lng: okCoords ? lng : null, rating, ratingCount, keywords: parseStringList(d.keywords, 30, 40), products,
    extra: extraObj, cardTheme,
    ownerUid: String(d.ownerUid || "").trim(), ownerName: String(d.ownerName || "").trim(), ownerEmail: String(d.ownerEmail || "").trim(),
    status: String(d.status || "approved").trim(), verified: d.verified === true, verifiedAt: d.verifiedAt || null, verifiedBy: String(d.verifiedBy || "").trim(), reviewedBy: String(d.reviewedBy || "").trim(), reviewedByEmail: String(d.reviewedByEmail || "").trim(), reviewedByName: String(d.reviewedByName || "").trim(),
    rejectReason: String(d.rejectReason || "").trim(), createdAt: d.createdAt || null, updatedAt: d.updatedAt || null,
    mapsUrl: okCoords ? `https://www.google.com/maps/search/?api=1&query=${lat},${lng}` : "", source: "firestore",
  };
}
const toPublicPlace = (i) => ({ id: i.id, name: i.name, category: i.category, phone: i.phone, whatsapp: i.whatsapp, address: i.address, hours: i.hours, description: i.description, logoUrl: i.logoUrl, coverUrl: i.coverUrl, isOpen: i.isOpen, hasDelivery: i.hasDelivery, lat: i.lat, lng: i.lng, rating: i.rating, ratingCount: i.ratingCount, keywords: i.keywords, products: i.products, matchedProducts: i.matchedProducts || i.products.slice(0, 12), extra: i.extra || {}, cardTheme: i.cardTheme || "standard", verified: i.verified, status: i.status, mapsUrl: i.mapsUrl, source: i.source });
const toOwnerPlace = (i) => ({ ...toPublicPlace(i), ownerUid: i.ownerUid, ownerName: i.ownerName, ownerEmail: i.ownerEmail, verifiedAt: i.verifiedAt, rejectReason: i.rejectReason, createdAt: i.createdAt, updatedAt: i.updatedAt });
const toAdminPlace = (i) => ({ ...toOwnerPlace(i), verifiedBy: i.verifiedBy, reviewedBy: i.reviewedBy || "", reviewedByEmail: i.reviewedByEmail || "", reviewedByName: i.reviewedByName || "" });
function buildEditablePatch(body, cfg) {
  const patch = {};
  if (hasOwn(body, "name")) patch.name = sanitizeText(body.name, 100);
  if (hasOwn(body, "category")) { const c = normalizeSlug(body.category); patch.category = c && (!cfg?.strictCategories || cfg.serviceCategories.some((x) => x.key === c)) ? c : "all"; }
  for (const [k, max] of [["phone", 30], ["whatsapp", 30], ["address", 220], ["hours", 120], ["description", 500]]) if (hasOwn(body, k)) patch[k] = sanitizeText(body[k], max);
  if (hasOwn(body, "logo_url") || hasOwn(body, "logoUrl")) patch.logoUrl = sanitizeHttps(body.logo_url ?? body.logoUrl);
  if (hasOwn(body, "cover_url") || hasOwn(body, "coverUrl")) patch.coverUrl = sanitizeHttps(body.cover_url ?? body.coverUrl);
  if (hasOwn(body, "is_open") || hasOwn(body, "isOpen")) { const v = body.is_open ?? body.isOpen; if (typeof v === "boolean") patch.isOpen = v; }
  if (hasOwn(body, "has_delivery") || hasOwn(body, "hasDelivery")) { const v = body.has_delivery ?? body.hasDelivery; if (typeof v === "boolean") patch.hasDelivery = v; }
  if (hasOwn(body, "lat")) patch.lat = toCoord(body.lat, -90, 90);
  if (hasOwn(body, "lng")) patch.lng = toCoord(body.lng, -180, 180);
  if (hasOwn(body, "keywords")) patch.keywords = parseStringList(body.keywords, 30, 40);
  if (hasOwn(body, "products")) patch.products = sanitizeProducts(body.products);
  if (hasOwn(body, "extra")) {
    const safeExtra = sanitizeExtra(body.extra);
    delete safeExtra.cardTheme;
    delete safeExtra.card_theme;
    patch.extra = safeExtra;
  }
  return patch;
}
function sanitizeProducts(raw) {
  if (!Array.isArray(raw)) return [];
  const out = [];
  for (const p of raw) {
    if (!p || typeof p !== "object") continue;
    const name = sanitizeText(p.name, 80); if (!name) continue;
    const price = toFinite(p.price);
    out.push({ name, price: price !== null && price >= 0 ? Math.round(price * 100) / 100 : null, unit: sanitizeText(p.unit, 30), available: typeof p.available === "boolean" ? p.available : true });
    if (out.length >= 50) break;
  }
  return out;
}
function parseFirestoreValue(v) {
  if (!v || typeof v !== "object") return null;
  if ("stringValue" in v) return v.stringValue;
  if ("booleanValue" in v) return v.booleanValue;
  if ("integerValue" in v) return Number(v.integerValue);
  if ("doubleValue" in v) return Number(v.doubleValue);
  if ("nullValue" in v) return null;
  if ("timestampValue" in v) return v.timestampValue;
  if ("arrayValue" in v) return Array.isArray(v.arrayValue?.values) ? v.arrayValue.values.map(parseFirestoreValue).filter((x) => x !== null) : [];
  if ("mapValue" in v) return v.mapValue?.fields && typeof v.mapValue.fields === "object" ? Object.fromEntries(Object.entries(v.mapValue.fields).map(([k, val]) => [k, parseFirestoreValue(val)])) : {};
  return null;
}
function encodeFirestoreValue(val) {
  if (val === null || val === undefined) return { nullValue: null };
  if (typeof val === "boolean") return { booleanValue: val };
  if (typeof val === "number") return !Number.isFinite(val) ? { nullValue: null } : Number.isInteger(val) ? { integerValue: String(val) } : { doubleValue: val };
  if (typeof val === "string") return { stringValue: val };
  if (Array.isArray(val)) return { arrayValue: { values: val.map(encodeFirestoreValue) } };
  if (typeof val === "object") return { mapValue: { fields: Object.fromEntries(Object.entries(val).map(([k, v]) => [k, encodeFirestoreValue(v)])) } };
  return { nullValue: null };
}

function stemAr(tok) {
  let s = tok;
  if (s.length > 4 && (s.startsWith("وال") || s.startsWith("بال") || s.startsWith("لل"))) s = s.slice(s.startsWith("لل") ? 2 : 3);
  else if (s.length > 3 && s.startsWith("ال")) s = s.slice(2);
  else if (s.length > 4 && (s.startsWith("و") || s.startsWith("ب") || s.startsWith("ل"))) s = s.slice(1);
  return s;
}
function extractSearchTokens(query, stopWords) {
  return normalizeAr(query)
    .split(" ")
    .filter((t) => (t.length >= 3 || SHORT_VALID_TOKENS.has(t)) && !stopWords.has(t));
}
function tokenMatchesWords(words, tok) {
  const stem = stemAr(tok);
  for (const w of words) {
    if (w === tok) return true;
    const wStem = stemAr(w);
    if (stem.length >= 3 && wStem === stem) return true;
    if (tok.length >= 4 && (w.startsWith(tok) || (stem.length >= 4 && wStem.startsWith(stem)))) return true;
  }
  return false;
}
function scoreTextItems(items, query, stopWords, textFn, limit, requireHit) {
  if (!Array.isArray(items) || items.length === 0) return [];
  const tokens = extractSearchTokens(query, stopWords);
  if (tokens.length === 0) return requireHit ? [] : items.slice(0, limit);
  const scored = items.map((entry) => {
    const words = normalizeAr(textFn(entry)).split(" ").filter(Boolean); let score = 0;
    for (const tok of tokens) { if (tokenMatchesWords(words, tok)) score += 10; }
    return { entry, score };
  });
  const hits = scored.filter((x) => x.score > 0).sort((a, b) => b.score - a.score).map((x) => x.entry);
  return (hits.length > 0 ? hits : requireHit ? [] : items).slice(0, limit);
}
function rankServices(services, query, intents, cfg) {
  if (!Array.isArray(services) || services.length === 0) return [];
  const stopWords = getStopWords(cfg), tokens = extractSearchTokens(query, stopWords);
  const noFilterText = tokens.length === 0 && !intents.category;
  return services.map((item) => {
    const wName = normalizeAr(item.name).split(" ").filter(Boolean);
    const wAddr = normalizeAr(item.address).split(" ").filter(Boolean);
    const wDesc = normalizeAr(item.description).split(" ").filter(Boolean);
    const wKw = normalizeAr(item.keywords.join(" ")).split(" ").filter(Boolean);
    let score = 0; const matchedProducts = [];
    for (const tok of tokens) {
      if (tokenMatchesWords(wName, tok)) score += 14;
      if (tokenMatchesWords(wKw, tok)) score += 10;
      if (tokenMatchesWords(wDesc, tok)) score += 8;
      if (tokenMatchesWords(wAddr, tok)) score += 5;
    }
    for (const prod of item.products) {
      const wProd = normalizeAr(prod.name).split(" ").filter(Boolean);
      if (tokens.some((tok) => tokenMatchesWords(wProd, tok))) { score += prod.available ? 16 : 6; matchedProducts.push(prod); }
    }
    if (intents.category && item.category === intents.category) score += tokens.length === 0 ? 10 : 6;
    if (score > 0 || noFilterText) {
      if (intents.wantsOpen && item.isOpen === true) score += 7;
      if (intents.wantsDelivery && item.hasDelivery === true) score += 7;
      if (intents.wantsVerified && item.verified === true) score += 8;
      if (score > 0 && intents.wantsPrice && item.products.length > 0) score += 4;
    }
    if (score >= 6 && item.verified) score += 3;
    return { item, score, matchedProducts };
  }).filter((e) => e.score >= 6).sort((a, b) => b.score - a.score).slice(0, 8)
    .map(({ item, matchedProducts }) => ({ ...item, matchedProducts: matchedProducts.length > 0 ? matchedProducts.slice(0, 12) : item.products.slice(0, 12) }));
}
async function replyWithGemini(env, query, history, candidates, intents, totalCount, marketPrices, sectionItems, cfg, communityContext = "") {
  const hasPlaces = candidates.length > 0, hasPrices = marketPrices.length > 0, hasSec = sectionItems.length > 0, hasComm = Boolean(communityContext);
  const compact = hasPlaces ? candidates.map((c, idx) => ({
    index: idx, name: c.name, verified: c.verified ? "موثق من الإدارة" : "غير موثق", category: c.category, address: c.address, phone: c.phone, hours: c.hours || "غير محدد",
    status: c.isOpen === true ? "مفتوح الآن" : c.isOpen === false ? "مغلق حالياً" : "غير محدد",
    delivery: c.hasDelivery === true ? "متاح توصيل" : c.hasDelivery === false ? "لا يوجد توصيل" : "غير محدد",
    description: c.description, products: (c.matchedProducts || c.products || []).slice(0, 12).map((p) => ({ name: p.name, price_egp: p.price, unit: p.unit, available: p.available })),
  })) : [];
  const svcLabels = (cfg?.serviceCategories || []).filter((c) => c.active !== false && c.key !== "all").map((c) => c.label);
  const customLabels = (cfg?.customSections || []).filter((c) => c.active !== false && c.publicRead !== false).map((c) => c.label);
  const appSectionsLine = `أقسام الدليل المتاحة في التطبيق: ${svcLabels.join("، ")}. وأقسام وخدمات إضافية: ${[...customLabels, "بورصة وأسعار اليوم", "مواقيت الصلاة", "أرقام الطوارئ الفورية"].join("، ")}.`;
  const hint = cfg?.assistantSystemHint ? ` ${cfg.assistantSystemHint}` : "";
  const who = `أنت المساعد الذكي والصوتي لتطبيق ${cfg?.appName || "شبرامنت لايف"} (${cfg?.cityName || "شبرامنت، أبو النمرس، الجيزة"}). أجب باللهجة المصرية الودودة والمهذبة في 1 إلى 4 جمل واضحة بدون إيموجي أو ماركداون. اكتب جميع الأسعار وأرقام الهواتف بالأرقام الإنجليزية العادية فقط (مثل: 1.5 جنيه، 011...) ويُمنع تماماً كتابة أي رقم أو سعر أو رقم هاتف بالحروف. راعِ سياق المحادثة السابق عند الإجابة عن أي سؤال متابعة.`;
  const chatRule = "مهم جداً: أنت أيضاً رفيق دردشة ومساعد ذكاء اصطناعي عام! إذا كان كلام المستخدم دردشة عادية، تحية، سؤال معلومات عامة (مثل أسئلة عن الجيزة أو شبرامنت أو مصر أو أي بلد أو مدينة أو تاريخ أو ثقافة أو نصيحة أو متابعة لسؤال عام سابق)، أو طلباً خاصاً موجهاً لك (مثل: اكتبلي بوست، صغلي رسالة، احسبلي، لخّصلي، ترجملي، اشرحلي، ساعدني بفكرة)، أو سؤالاً عن أقسام التطبيق ومميزاته: تجاهل أي نتائج بحث مرفقة تماماً (سواء من الدليل أو أقسام المجتمع)، وأجب عليه بشكل طبيعي ومفيد من معرفتك، واجعل is_chat: true وbest_index: -1، ولا تقل أبداً إن النشاط غير مسجل في الدليل.";
  const localRule = hasPlaces || hasPrices || hasSec || hasComm
    ? "أما إذا كان المستخدم يبحث فعلياً عن نشاط أو محل أو خدمة أو منتج أو سعر أو بلاغ أو تنبيه أو تبرع بالدم أو خدمة في أقسام المجتمع (مثل كابتن دليفري أو سوق مستعمل أو وظائف) داخل شبرامنت: فاعتمد حصرياً على البيانات المرفقة ولا تخترع أي محل أو سعر أو رقم هاتف أو عنوان أو بلاغ أو حالة توثيق. اذكر إن كان النشاط موثقاً من الإدارة إذا كانت القيمة 'موثق من الإدارة' فقط، واجعل is_chat: false. " +
      (intents.wantsReports ? "إذا كان يسأل عن البلاغات أو المشاكل بالبلد، اذكر البلاغات المعتمدة المرفقة بوضوح (النوع والعنوان والمكان وحالته ورد الإدارة إن وجد). " : "") +
      (intents.wantsAlerts ? "إذا كان يسأل عن التنبيهات أو الإعلانات، اذكر التنبيهات المرفقة بوضوح. " : "") +
      (intents.wantsBlood ? "إذا كان يسأل عن التبرع بالدم، اذكر الفصيلة والمكان والرقم من النداءات المرفقة بوضوح. " : "") +
      (intents.wantsPrice ? "إذا كان يسأل عن الأسعار، قارن الأسعار المذكورة بوضوح واذكر أرخص خيار متاح أو سعر البورصة المسجل. " : "") +
      (intents.wantsOpen ? "أبرز المحلات المفتوحة أولاً. " : "") + (intents.wantsDelivery ? "اذكر إن كان التوصيل متاحاً أم لا حسب البيانات فقط. " : "")
    : `أما فقط إذا كان المستخدم يبحث تحديداً عن محل أو عيادة أو صيدلية أو صنايعي أو منتج أو سعر محدد في شبرامنت (أو عن بلاغ/تنبيه/تبرع بالدم) ولم توجد بيانات مطابقة مرفقة: فوضّح بلطف أنه غير مسجل حالياً (إجمالي الأنشطة المعتمدة حالياً ${totalCount}) واقترح تسجيل الدخول بجوجل لإضافته أو استخدام زر البلاغات، ولا تخترع أبداً أي محل أو رقم هاتف أو سعر، واجعل is_chat: false.`;
  const sys = `${who} ${chatRule} ${localRule}${hint} أرجع JSON فقط بهذا الشكل: {"reply_ar":"النص","best_index":-1,"is_chat":true} (اجعل is_chat: false وbest_index برقم النتيجة فقط عند البحث الفعلي عن محل أو خدمة أو سعر أو بلاغ).`;
  const histText = history.map((m) => `${m.role}: ${m.text}`).join("\n");
  const userPrompt = `${appSectionsLine}\n` +
    (histText ? `سياق المحادثة السابق:\n${histText}\n\n` : "") + `سؤال المستخدم: ${query}` +
    (hasPlaces ? `\nنتائج دليل الأنشطة: ${JSON.stringify(compact)}` : "") +
    (hasPrices ? `\nأسعار بورصة اليوم المسجلة: ${JSON.stringify(marketPrices)}` : "") +
    (hasSec ? `\nالبلاغات المعتمدة والتنبيهات ونداءات الدم وأقسام التطبيق المسجلة: ${JSON.stringify(sectionItems)}` : "") +
    (hasComm ? `\nنتائج اختيارية من أقسام المجتمع الـ 8 والجروب العام (تجاهلها تماماً إن كانت الرسالة دردشة أو سؤالاً عاماً): ${communityContext}` : "");
  const temp = hasPlaces || hasPrices || hasSec || hasComm ? 0.25 : 0.45;
  const raw = await callGemini(env, sys, userPrompt, temp, 2048, cfg), parsed = parseJsonSafe(raw);
  if (parsed?.reply_ar && typeof parsed.reply_ar === "string") {
    const isChat = Boolean(parsed.is_chat);
    const r = parsed.best_index !== undefined ? parsed.best_index : 0, numIdx = typeof r === "string" ? Number(r) : r;
    const validIdx = !isChat && hasPlaces && Number.isInteger(numIdx) && numIdx >= 0 && numIdx < candidates.length ? numIdx : (isChat ? -1 : 0);
    return { reply_ar: parsed.reply_ar.trim(), bestIndex: validIdx, isChat };
  }
  return null;
}
const parseHistory = (raw) => Array.isArray(raw) ? raw.slice(-6).map((m) => ({ role: m?.role === "assistant" ? "المساعد" : "المستخدم", text: String(m?.text || "").trim().slice(0, 260) })).filter((m) => m.text) : [];
async function callGemini(env, sys, userPrompt, temperature, maxTokens, cfg) {
  const apiKey = getAiKey(env), { model } = getAiModelInfo(env, cfg);
  try {
    const res = await fetchWithTimeout(`https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent`, {
      method: "POST", headers: { "Content-Type": "application/json", "x-goog-api-key": apiKey },
      body: JSON.stringify({ systemInstruction: { parts: [{ text: sys }] }, contents: [{ parts: [{ text: userPrompt }] }], generationConfig: { responseMimeType: "application/json", temperature, maxOutputTokens: maxTokens } }),
    }, 15000);
    if (!res.ok) { console.error("Gemini error:", res.status, await res.text()); return ""; }
    const parts = (await res.json())?.candidates?.[0]?.content?.parts;
    return Array.isArray(parts) ? parts.filter((p) => p && typeof p.text === "string" && !p.thought).map((p) => p.text).join("") : "";
  } catch (err) { console.error("Gemini call error:", err); return ""; }
}
async function fetchWithTimeout(url, options, timeoutMs) {
  const controller = new AbortController(), timer = setTimeout(() => controller.abort(), timeoutMs);
  try { return await fetch(url, { ...options, signal: controller.signal }); } finally { clearTimeout(timer); }
}
function parseJsonSafe(rawText) {
  const cleaned = String(rawText || "").replace(/```json/gi, "").replace(/```/g, "").trim();
  if (!cleaned) return null;
  try { return JSON.parse(cleaned); } catch { const m = cleaned.match(/\{[\s\S]*\}/); try { return m ? JSON.parse(m[0]) : null; } catch { return null; } }
}
function parseGoogleError(errBody) {
  const raw = String(errBody || "");
  try { const j = JSON.parse(raw); return [j?.error?.status, j?.error?.message].filter(Boolean).join(" | ") || raw.slice(0, 350); } catch { return raw.slice(0, 350); }
}
