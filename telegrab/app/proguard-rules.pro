# ---------------------------------------------------------------- TDLib
# The JSON bridge is called from C through JNI; its methods must keep their
# names or the native side cannot find them.
-keep class com.wordtek.telegrab.tdlib.TdJsonBridge { *; }
-keepclasseswithmembernames class * { native <methods>; }

# ------------------------------------------------------ kotlinx.serialization
# Serializers are generated, not reflective, but the companion/serializer hooks
# still have to survive shrinking.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class com.wordtek.telegrab.** {
    *** Companion;
}
-keepclasseswithmembers class com.wordtek.telegrab.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# --------------------------------------------------- Storage Access Framework
# FileSaver writes through DocumentFile when the user picks a folder. R8 reaches
# the concrete subclasses only through the abstract base's static factories, so
# the hierarchy is pinned explicitly rather than left to the optimiser.
-keep class androidx.documentfile.provider.** { *; }

# ------------------------------------------------------------- androidx.webkit
# WebSettingsCompat talks to the WebView provider across a reflective boundary;
# the boundary interfaces must keep their names on both sides.
-keep class androidx.webkit.** { *; }
-keep interface org.chromium.support_lib_boundary.** { *; }
-dontwarn org.chromium.support_lib_boundary.**

# --------------------------------------------------------------------- media3
# PlayerView is inflated from code but reaches platform views reflectively.
-keep class androidx.media3.ui.** { *; }
-dontwarn androidx.media3.**
