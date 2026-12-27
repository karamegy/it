package io.github.karamegy.it;

import android.app.Application;

import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import com.google.android.gms.maps.MapsInitializer;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.crashlytics.FirebaseCrashlytics;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreSettings;
import com.google.firebase.firestore.PersistentCacheSettings;

import java.util.concurrent.TimeUnit;

public class ShabramantApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();

        // تفعيل Firebase Crashlytics لرصد الأعطال أثناء الاختبار المغلق والإنتاج
        try {
            FirebaseCrashlytics crashlytics = FirebaseCrashlytics.getInstance();
            crashlytics.setCrashlyticsCollectionEnabled(true);
            crashlytics.setCustomKey("app_version_name", BuildConfig.VERSION_NAME);
            crashlytics.setCustomKey("app_version_code", BuildConfig.VERSION_CODE);
        } catch (Throwable ignored) {
        }

        // تفعيل أحدث محرك لخرائط جوجل من البداية لضمان عمل MapColorScheme بثبات
        try {
            MapsInitializer.initialize(getApplicationContext(), MapsInitializer.Renderer.LATEST, null);
        } catch (Throwable ignored) {
        }

        // إنشاء قنوات الإشعارات مبكراً حتى تصل الإشعارات في الخلفية فوراً
        NotificationHelper.createChannels(this);

        // تفعيل التخزين المحلي الدائم لـ Firestore للعمل داخل القرية حتى عند ضعف الشبكة
        FirebaseFirestoreSettings settings = new FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(
                        PersistentCacheSettings.newBuilder()
                                .setSizeBytes(FirebaseFirestoreSettings.CACHE_SIZE_UNLIMITED)
                                .build()
                )
                .build();
        FirebaseFirestore.getInstance().setFirestoreSettings(settings);

        // مزامنة اشتراكات المواضيع بأمان
        try {
            FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
            boolean isAdmin = NotificationHelper.isAdminCachedOrLocal(this, user);
            NotificationHelper.syncTopics(this, isAdmin);
        } catch (Throwable ignored) {
        }

        // جدولة مزامنة خفيفة كل 6 ساعات عند توفر الإنترنت
        scheduleBackgroundSync();
    }

    private void scheduleBackgroundSync() {
        Constraints constraints = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();

        PeriodicWorkRequest syncRequest =
                new PeriodicWorkRequest.Builder(SyncWorker.class, 6, TimeUnit.HOURS)
                        .setConstraints(constraints)
                        .build();

        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                "shabramant_cache_sync",
                ExistingPeriodicWorkPolicy.KEEP,
                syncRequest
        );
    }
}
