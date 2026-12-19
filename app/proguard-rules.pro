# The dashboard hook is called from the page's JavaScript, so its name and methods must survive.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes *Annotation*
-keep class io.github.stardust.myvodafone.VodafoneWebFallback$Bridge { *; }
