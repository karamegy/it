package io.github.karamegy.it;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.webkit.CookieManager;
import android.webkit.WebStorage;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONObject;

import java.io.File;

/**
 * بوابة تشغيل القسم العاشر: كرم AI الشامل (Karam AI) داخل تطبيق شبرامنت لايف.
 * يفتح شاشة {@link KaramAiActivity} الكاملة التي تعرض منظومة كرم AI الرسمية بالكامل
 * (فيديوهات يوتيوب، بحث ويب حي، توليد وتعديل الصور والفيديو، خرائط، ومحادثة صوتية لكل أهالي شبرامنت).
 */
public final class ShabramantKaramAiHelper {

    public interface Callbacks {
        boolean isAdmin();
        void onSendBackendRequest(@NonNull JSONObject payload, boolean requireToken,
                                  @NonNull ShabramantModelsAndUtils.BackendCallback callback);
        void onRequestPhotoPick();
        void onSpeakText(@NonNull String text);
        void onStopSpeaking();
    }

    static final String PREFS = "shabramant_karam_ai_v1";
    private static final String MEDIA_CACHE_DIR = "karam_ai_media";

    private final AppCompatActivity activity;
    private final Callbacks callbacks;

    public ShabramantKaramAiHelper(@NonNull AppCompatActivity activity, @NonNull Callbacks callbacks) {
        this.activity = activity;
        this.callbacks = callbacks;
    }

    public boolean isWaitingForPhoto() {
        return false;
    }

    public void clearPendingPhotoPick() {
        // اختيار الصور والملفات يتم مباشرة داخل KaramAiActivity
    }

    public void handlePickedPhotoUri(@NonNull Uri uri) {
        // اختيار الصور والملفات يتم مباشرة داخل KaramAiActivity
    }

    public void cleanupOnDestroy() {
        // تنظيف WebView يتم تلقائياً داخل KaramAiActivity.onDestroy()
    }

    public static void clearAllLocalData(@NonNull Context ctx) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply();
        try {
            WebStorage.getInstance().deleteAllData();
            CookieManager.getInstance().removeAllCookies(null);
        } catch (Throwable ignored) {}
        try {
            File dir = new File(ctx.getCacheDir(), MEDIA_CACHE_DIR);
            if (dir.exists() && dir.isDirectory()) {
                File[] files = dir.listFiles();
                if (files != null) {
                    for (File f : files) {
                        //noinspection ResultOfMethodCallIgnored
                        f.delete();
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    public void showKaramAiSheet() {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        if (!ShabramantFeatureControls.isEnabled(activity, ShabramantFeatureControls.FLAG_KARAM_AI)
                && !callbacks.isAdmin()) {
            Toast.makeText(activity, "قسم كرم AI متوقف مؤقتاً من الإدارة", Toast.LENGTH_SHORT).show();
            return;
        }
        callbacks.onStopSpeaking();
        activity.startActivity(new Intent(activity, KaramAiActivity.class));
    }
}
