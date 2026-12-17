package io.github.karamegy.it;

import android.app.Application;

import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import com.google.android.material.color.DynamicColors;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreSettings;
import com.google.firebase.firestore.PersistentCacheSettings;

import java.util.concurrent.TimeUnit;

public class ShabramantApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();

        // تفعيل ألوان Material You الديناميكية المتكيفة مع خلفية جهاز المستخدم
        DynamicColors.applyToActivitiesIfAvailable(this);

        // تفعيل التخزين المحلي الدائم لـ Firestore للعمل داخل القرية حتى عند ضعف الشبكة
        FirebaseFirestoreSettings settings = new FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(
                        PersistentCacheSettings.newBuilder()
                                .setSizeBytes(FirebaseFirestoreSettings.CACHE_SIZE_UNLIMITED)
                                .build()
                )
                .build();
        FirebaseFirestore.getInstance().setFirestoreSettings(settings);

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
