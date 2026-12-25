# AndroidJUnitRunner is loaded in the target application process.
# Keep its runtime tracing dependency in the release-verification APK.
-keep class androidx.tracing.** { *; }

# AndroidX Test's runner-side helpers execute in the target process.
-keep class kotlin.** { *; }

# The lifecycle instrumentation test calls Activity.lifecycle on MainActivity.
# Keep the inherited AndroidX accessor name stable across the separately shrunk
# target and test APKs; this rule exists only in releaseVerification.
-keepclassmembers class com.example.MainActivity {
    public androidx.lifecycle.Lifecycle getLifecycle();
}
