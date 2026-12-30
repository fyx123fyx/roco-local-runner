# The MVP does not enable shrinking. Keep JavaScript bridge names if shrinking is enabled later.
-keepclassmembers class com.rocolocal.app.MainActivity$ErrorPageBridge {
    @android.webkit.JavascriptInterface <methods>;
}
