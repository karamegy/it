# الحفاظ على أرقام الأسطر لتحليل الأعطال بوضوح في Google Play
-keepattributes SourceFile,LineNumberTable,Signature,*Annotation*,InnerClasses,EnclosingMethod

# الحفاظ على موديلات البيانات لتجنب أي أعطال مع Firebase Firestore
-keep class io.github.karamegy.it.ShabramantModelsAndUtils** { *; }

# الحفاظ على المكونات الأساسية التي يتم استدعاؤها من النظام أو الـ XML
-keep class io.github.karamegy.it.ShabramantApp { *; }
-keep class io.github.karamegy.it.ReportEffectView { *; }
-keep class io.github.karamegy.it.SyncWorker { *; }
-keep class io.github.karamegy.it.ShabramantMessagingService { *; }

# الحفاظ على منشئات الـ Custom Views في ملفات التصميم
-keepclasseswithmembers class * extends android.view.View {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}

# Firebase Firestore
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
}

# Lottie
-keep class com.airbnb.lottie.** { *; }

# Glide
-keep public class * implements com.bumptech.glide.module.GlideModule
-keep class * extends com.bumptech.glide.module.AppGlideModule {
    <init>(...);
}
-keep public enum com.bumptech.glide.load.ImageHeaderParser$** {
    **[] $VALUES;
    public *;
}

# منع تحذيرات R8 مع OkHttp و Guava
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn com.google.j2objc.annotations.**
