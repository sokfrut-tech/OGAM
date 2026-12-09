package ai.offgridmobile.voice.research

/** JNI-only bridge for the isolated research smoke APK. */
class SupertonicSmokeBridge private constructor() {
    fun interface PcmChunkCallback {
        fun onPcmChunk(samples: FloatArray, isFinal: Boolean)
    }

    companion object {
        init {
            System.loadLibrary("LiteRt")
            System.loadLibrary("jarvis_supertonic_smoke")
        }

        @JvmStatic external fun nativeCreate(
            durationPath: String,
            textEncoderPath: String,
            vectorEstimatorPath: String,
            vocoderPath: String,
            tokenizerDir: String,
            voiceStylesDir: String,
            hwAccel: Boolean,
        ): Long

        @JvmStatic external fun nativeDestroy(handle: Long)

        @JvmStatic external fun nativeBeginRequest(handle: Long): Long

        @JvmStatic external fun nativeCancelGeneration(handle: Long, generation: Long)

        @JvmStatic external fun nativeSynthesize(
            handle: Long,
            generation: Long,
            text: String,
            language: String,
            callback: PcmChunkCallback,
        )
    }
}
