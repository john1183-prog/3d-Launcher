# Android's instrumentation runtime does not include Java compiler APIs.
# Error Prone annotation metadata references this compiler-only enum; it is
# not loaded by application or test execution on Android.
-dontwarn javax.lang.model.element.Modifier

# AndroidJUnitRunner calls this library from its instrumentation entry point.
-keep class androidx.tracing.** { *; }
