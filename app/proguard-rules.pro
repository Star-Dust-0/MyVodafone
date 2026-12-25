# The dashboard hook is called from the page's JavaScript, so its name and methods must survive.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes *Annotation*
-keep class io.github.stardust.myvodafone.VodafoneWebFallback$Bridge { *; }

# kotlinx.serialization keeps its generated serializers on the classes it annotates.
-keepattributes InnerClasses,Signature
-keepclassmembers @kotlinx.serialization.Serializable class * {
    static **$* *;
    static ** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclassmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class io.github.stardust.myvodafone.**$$serializer { *; }

# OkHttp ships optional platform integrations that R8 cannot see.
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn kotlinx.parcelize.**
