package ai.offgridmobile.voice.research

import java.io.File

/**
 * Structural validation only. This does NOT authenticate model bytes; the
 * pinned SHA-256 manifest remains a separate required gate.
 */
internal object ModelAssetLayout {
    data class Paths(
        val duration: File,
        val encoder: File,
        val vector: File,
        val vocoder: File,
        val tokenizerDir: File,
        val voiceStylesDir: File,
        val config: File,
    )

    private val requiredVoices =
        (1..5).flatMap { listOf("F$it.json", "M$it.json") }.toSet()

    fun validate(root: File): Paths {
        require(root.isDirectory) { "Model directory does not exist." }

        fun exactlyOne(name: String): File {
            val matches = root.walkTopDown().filter { it.isFile && it.name == name }.toList()
            require(matches.size == 1) {
                "Expected exactly one $name; found ${matches.size}."
            }
            return matches.single()
        }

        val tokenizerDirs = root.walkTopDown().filter {
            it.isDirectory &&
                File(it, "unicode_indexer.json").isFile &&
                File(it, "tts.json").isFile
        }.toList()
        require(tokenizerDirs.size == 1) {
            "Expected exactly one tokenizer directory with unicode_indexer.json and tts.json."
        }

        val voiceDirs = root.walkTopDown().filter { directory ->
            directory.isDirectory && directory.listFiles()?.any { child ->
                child.isFile && child.name in requiredVoices
            } == true
        }.toList()
        require(voiceDirs.size == 1) { "Expected exactly one voice_styles directory." }
        val voiceDir = voiceDirs.single()
        val voiceFiles = voiceDir.walkTopDown()
            .filter { it.isFile && it.name in requiredVoices }
            .toList()
        val names = voiceFiles.map { it.name }
        val missing = requiredVoices - names.toSet()
        val duplicates = names.groupingBy { it }.eachCount().filterValues { it != 1 }.keys
        require(missing.isEmpty() && duplicates.isEmpty() && names.size == requiredVoices.size) {
            "Voice styles incomplete or duplicated; missing=$missing duplicates=$duplicates."
        }

        return Paths(
            duration = exactlyOne("duration_predictor.tflite"),
            encoder = exactlyOne("text_encoder.tflite"),
            vector = exactlyOne("vector_estimator.tflite"),
            vocoder = exactlyOne("vocoder.tflite"),
            tokenizerDir = tokenizerDirs.single(),
            voiceStylesDir = voiceDir,
            config = exactlyOne("config.json"),
        )
    }
}
