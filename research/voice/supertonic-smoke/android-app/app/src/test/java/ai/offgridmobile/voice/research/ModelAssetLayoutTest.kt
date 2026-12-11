package ai.offgridmobile.voice.research

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ModelAssetLayoutTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private fun validBundle(): File {
        val root = temporary.newFolder("bundle")
        listOf(
            "duration_predictor.tflite",
            "text_encoder.tflite",
            "vector_estimator.tflite",
            "vocoder.tflite",
            "config.json",
            "tts.json",
            "unicode_indexer.json",
        ).forEach { File(root, it).writeText("{}") }
        val voices = File(root, "voice_styles")
        check(voices.mkdirs())
        (1..5).forEach { index ->
            File(voices, "F$index.json").writeText("{}")
            File(voices, "M$index.json").writeText("{}")
        }
        return root
    }

    @Test
    fun acceptsAllFourGraphsTokenizerConfigAndTenVoiceStyles() {
        val paths = ModelAssetLayout.validate(validBundle())
        assertEquals("duration_predictor.tflite", paths.duration.name)
        assertEquals("text_encoder.tflite", paths.encoder.name)
        assertEquals("vector_estimator.tflite", paths.vector.name)
        assertEquals("vocoder.tflite", paths.vocoder.name)
        assertEquals("config.json", paths.config.name)
        assertEquals("voice_styles", paths.voiceStylesDir.name)
    }

    @Test
    fun rejectsMissingVoiceStyle() {
        val root = validBundle()
        check(File(root, "voice_styles/F5.json").delete())
        assertThrows(IllegalArgumentException::class.java) {
            ModelAssetLayout.validate(root)
        }
    }

    @Test
    fun rejectsDuplicateRequiredGraph() {
        val root = validBundle()
        val duplicateDir = File(root, "duplicate")
        check(duplicateDir.mkdirs())
        File(duplicateDir, "vocoder.tflite").writeText("duplicate")
        assertThrows(IllegalArgumentException::class.java) {
            ModelAssetLayout.validate(root)
        }
    }

    @Test
    fun rejectsMissingConfig() {
        val root = validBundle()
        check(File(root, "config.json").delete())
        assertThrows(IllegalArgumentException::class.java) {
            ModelAssetLayout.validate(root)
        }
    }
}
