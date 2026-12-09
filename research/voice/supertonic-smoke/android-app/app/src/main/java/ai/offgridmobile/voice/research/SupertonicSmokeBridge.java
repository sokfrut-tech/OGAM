package ai.offgridmobile.voice.research;

/** JNI-only bridge for the isolated research smoke APK. */
public final class SupertonicSmokeBridge {
    static {
        System.loadLibrary("LiteRt");
        System.loadLibrary("jarvis_supertonic_smoke");
    }

    private SupertonicSmokeBridge() {}

    public interface PcmChunkCallback {
        void onPcmChunk(float[] samples, boolean isFinal);
    }

    public static native long nativeCreate(
        String durationPath,
        String textEncoderPath,
        String vectorEstimatorPath,
        String vocoderPath,
        String tokenizerDir,
        String voiceStylesDir,
        boolean hwAccel
    );

    public static native void nativeDestroy(long handle);

    public static native long nativeBeginRequest(long handle);

    public static native void nativeCancelGeneration(long handle, long generation);

    public static native void nativeSynthesize(
        long handle,
        long generation,
        String text,
        String language,
        PcmChunkCallback callback
    );
}
