# ==================== Shabramant Live — R8 / ProGuard Rules ====================

# Preserve line numbers and source file names for readable Firebase Crashlytics stack traces
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod
-renamesourcefileattribute SourceFile

# Keep app classes, ViewBinding, and WebView @JavascriptInterface bridges safely
-keep class io.github.karamegy.it.** { *; }
-keep class io.github.karamegy.it.databinding.** { *; }
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Keep custom Views instantiated from XML
-keepclasseswithmembers class * extends android.view.View {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}

# Google Maps Android Utils (Marker Clustering)
-keep class com.google.maps.android.** { *; }
-dontwarn com.google.maps.android.**

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Glide
-keep public class * implements com.bumptech.glide.module.GlideModule
-keep class * extends com.bumptech.glide.module.AppGlideModule {
    <init>(...);
}
-keep public enum com.bumptech.glide.load.ImageHeaderParser$** {
    **[] $VALUES;
    public *;
}

# Lottie
-keep class com.airbnb.lottie.** { *; }

# Firebase & Google Play Core
-keep class com.google.firebase.** { *; }
-keep class com.google.android.play.core.** { *; }
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.lang.model.**
