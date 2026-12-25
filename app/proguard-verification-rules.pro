# AndroidJUnitRunner is loaded in the target application process.
# Keep its runtime tracing dependency in the release-verification APK.
-keep class androidx.tracing.** { *; }
