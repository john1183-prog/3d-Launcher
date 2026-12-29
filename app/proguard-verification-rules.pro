# AndroidJUnitRunner is loaded in the target application process.
# Keep its runtime tracing dependency in the release-verification APK.
-keep class androidx.tracing.** { *; }

# AndroidX Test's runner-side helpers execute in the target process.
-keep class kotlin.** { *; }

# Instrumentation constructs GLTextureView directly and inspects these state fields.
# R8 otherwise removes the constructor because it is only referenced from the test APK,
# and obfuscates private field names used by the regression test's reflection checks.
# Keep only the members required by this CI-only verification variant.
-keepclassmembers class com.example.GLTextureView {
    public <init>(android.content.Context, android.opengl.GLSurfaceView$Renderer, kotlin.jvm.functions.Function1, kotlin.jvm.functions.Function0);
    private android.graphics.SurfaceTexture surfaceTexture;
    private int surfaceWidth;
    private int surfaceHeight;
}
