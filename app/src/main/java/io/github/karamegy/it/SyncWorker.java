package io.github.karamegy.it;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.Source;

import org.json.JSONObject;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

public class SyncWorker extends Worker {

    private static final String PREFS_NAME = "shabramant_live_prefs";
    private static final String KEY_LAST_SYNC_MS = "last_sync_ms";
    private static final String DYNAMIC_PREFS_NAME = "shabramant_dynamic_prefs";
    private static final String KEY_CONFIG_JSON = "cached_app_config_json";
    private static final int DEFAULT_SERVICES_LIMIT = 300;
    private static final int MAX_RETRY_ATTEMPTS = 3;

    public SyncWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        FirebaseAuth auth = FirebaseAuth.getInstance();

        // التأكد من وجود جلسة مصادقة قبل المزامنة بدون استبدال حساب جوجل المسجّل
        try {
            if (auth.getCurrentUser() == null) {
                Tasks.await(auth.signInAnonymously(), 15, TimeUnit.SECONDS);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Result.retry();
        } catch (Exception ignored) {
            // نكمل المحاولة حتى لو كانت القواعد تسمح بالقراءة العامة للأنشطة المعتمدة
        }

        try {
            int servicesLimit = getConfiguredServicesLimit();

            // مزامنة الأنشطة المعتمدة فقط لتطابق قواعد أمان Firestore وتخزينها في الكاش الدائم
            Tasks.await(
                    db.collection("services")
                            .whereEqualTo("status", "approved")
                            .limit(servicesLimit)
                            .get(Source.SERVER),
                    25, TimeUnit.SECONDS
            );

            // إذا كان المستخدم مسجلاً بحساب جوجل، نحدّث حالة أنشطته الخاصة أيضاً في الكاش
            FirebaseUser currentUser = auth.getCurrentUser();
            if (currentUser != null && !currentUser.isAnonymous()) {
                if (!syncQuietly(
                        db.collection("services")
                                .whereEqualTo("ownerUid", currentUser.getUid())
                                .limit(20))) {
                    return Result.retry();
                }
            }

            // مزامنة اختيارية لباقي المجموعات بدون تعطيل المزامنة الأساسية
            if (!syncQuietly(db.collection("city_alerts").limit(5))) return Result.retry();
            if (!syncQuietly(db.collection("market_prices").limit(50))) return Result.retry();
            if (!syncQuietly(db.collection("blood_requests").limit(20))) return Result.retry();
            if (!syncQuietly(db.collection("app_config").limit(5))) return Result.retry();
            if (!syncQuietly(db.collection("sections_data").whereEqualTo("publicRead", true).limit(50))) {
                return Result.retry();
            }

            SharedPreferences prefs = getApplicationContext()
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            prefs.edit().putLong(KEY_LAST_SYNC_MS, System.currentTimeMillis()).apply();
            ShabramantWidgetProvider.refreshAllWidgets(getApplicationContext());

            return Result.success();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Result.retry();
        } catch (Exception e) {
            if (isPermanentFirestoreError(e)) {
                return Result.failure();
            }
            return getRunAttemptCount() < MAX_RETRY_ATTEMPTS
                    ? Result.retry()
                    : Result.failure();
        }
    }

    private int getConfiguredServicesLimit() {
        try {
            SharedPreferences dynPrefs = getApplicationContext()
                    .getSharedPreferences(DYNAMIC_PREFS_NAME, Context.MODE_PRIVATE);
            String raw = dynPrefs.getString(KEY_CONFIG_JSON, "");
            if (raw != null && !raw.isEmpty()) {
                int parsed = new JSONObject(raw).optInt("servicesQueryLimit", DEFAULT_SERVICES_LIMIT);
                return Math.max(50, Math.min(1000, parsed));
            }
        } catch (Exception ignored) {
        }
        return DEFAULT_SERVICES_LIMIT;
    }

    private boolean syncQuietly(@NonNull Query query) {
        try {
            Tasks.await(query.get(Source.SERVER), 10, TimeUnit.SECONDS);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception ignored) {
            // تجاهل مؤقت إذا لم تُضبط قواعد أو مستندات هذه المجموعة بعد
            return true;
        }
    }

    private boolean isPermanentFirestoreError(@NonNull Exception e) {
        Throwable cause = (e instanceof ExecutionException) ? e.getCause() : e;
        if (cause instanceof FirebaseFirestoreException) {
            FirebaseFirestoreException.Code code = ((FirebaseFirestoreException) cause).getCode();
            return code == FirebaseFirestoreException.Code.PERMISSION_DENIED
                    || code == FirebaseFirestoreException.Code.FAILED_PRECONDITION
                    || code == FirebaseFirestoreException.Code.INVALID_ARGUMENT;
        }
        return false;
    }
}
