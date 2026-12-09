package ai.offgridmobile.voice.research

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Debug
import android.os.StatFs
import android.os.SystemClock
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.max

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var input: EditText
    @Volatile private var nativeHandle = 0L
    private var activeGeneration = 0L
    @Volatile private var busy = false
    @Volatile private var destroyed = false

    companion object {
        private const val REQUEST_MODEL_FOLDER = 7301
        private const val MODEL_FOLDER_NAME = "supertonic-models"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        status.text = "Офлайн smoke harness. Выберите распакованную папку Supertonic-3 LiteRT."
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
        }
        val heading = TextView(this).apply {
            text = "Supertonic-3 · CPU smoke test"
            textSize = 22f
        }
        status = TextView(this).apply {
            textSize = 14f
            setPadding(0, 16, 0, 16)
        }
        input = EditText(this).apply {
            hint = "Введите фразу для синтеза"
            setText("Здравствуйте. Это автономная проверка синтеза русской речи.")
            minLines = 3
            maxLines = 5
            textSize = 16f
        }
        root.addView(heading)
        root.addView(status, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        root.addView(input, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        root.addView(actionButton("1. Выбрать папку моделей", ::chooseModelFolder))
        root.addView(actionButton("2. Загрузить модели (CPU)", ::loadModels))
        root.addView(actionButton("3. Синтезировать по-русски", ::synthesize))
        root.addView(actionButton("Отменить синтез", ::cancelSynthesis))
        root.addView(actionButton("Освободить модели", ::unloadModels))
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun actionButton(label: String, action: () -> Unit): Button =
        Button(this).apply {
            text = label
            setOnClickListener { action() }
        }

    private fun chooseModelFolder() {
        if (busy) {
            setStatus("Дождитесь завершения текущей операции.")
            return
        }
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, REQUEST_MODEL_FOLDER)
    }

    @Deprecated("Handled by the platform document-tree picker.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_MODEL_FOLDER || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: SecurityException) {
            // A one-time read grant is enough for the immediate copy operation.
        }
        copySelectedModels(uri)
    }

    private fun copySelectedModels(uri: Uri) {
        if (busy) return
        busy = true
        setStatus("Проверяю размер папки и свободное место…")
        thread(name = "supertonic-model-copy") {
            try {
                val source = DocumentFile.fromTreeUri(this, uri)
                    ?: error("Не удалось открыть выбранную папку.")
                val totalBytes = measureTree(source)
                val available = StatFs(filesDir.absolutePath).availableBytes
                require(totalBytes > 0L) { "В выбранной папке нет файлов." }
                require(available > totalBytes + 64L * 1024L * 1024L) {
                    "Недостаточно места: нужно примерно " + formatBytes(totalBytes) + " плюс запас 64 MiB."
                }

                val staging = File(filesDir, "$MODEL_FOLDER_NAME.staging")
                staging.deleteRecursively()
                check(staging.mkdirs()) { "Не удалось создать временную папку моделей." }
                copyChildren(source, staging)
                discoverModels(staging)

                val destination = File(filesDir, MODEL_FOLDER_NAME)
                if (destination.exists()) check(destination.deleteRecursively()) {
                    "Не удалось заменить предыдущую копию моделей."
                }
                check(staging.renameTo(destination)) { "Не удалось завершить копирование моделей." }
                val validated = discoverModels(destination)
                runOnUiThread {
                    if (destroyed || isFinishing || isDestroyed) return@runOnUiThread
                    busy = false
                    setStatus(
                        "Модели скопированы в приватное хранилище приложения.\n" +
                            "Размер: " + formatBytes(totalBytes) + "\n" +
                            "Базовые графы, tokenizer и voice styles найдены.\n" +
                            "Duration graph: " + validated.duration.name
                    )
                }
            } catch (error: Exception) {
                runOnUiThread {
                    if (destroyed || isFinishing || isDestroyed) return@runOnUiThread
                    busy = false
                    setStatus("Ошибка копирования/проверки: " + error.message)
                }
            }
        }
    }

    private data class ModelPaths(
        val duration: File,
        val encoder: File,
        val vector: File,
        val vocoder: File,
        val tokenizerDir: File,
        val voiceStylesDir: File,
    )

    private fun discoverModels(root: File): ModelPaths {
        require(root.isDirectory) { "Папка моделей не найдена." }
        fun exactlyOne(name: String): File {
            val matches = root.walkTopDown().filter { it.isFile && it.name == name }.toList()
            require(matches.size == 1) {
                "Ожидается ровно один файл " + name + ", найдено: " + matches.size + "."
            }
            return matches.single()
        }
        val tokenizerDirs = root.walkTopDown().filter {
            it.isDirectory &&
                File(it, "unicode_indexer.json").isFile &&
                File(it, "tts.json").isFile
        }.toList()
        require(tokenizerDirs.size == 1) {
            "Не найдена единственная папка tokenizer с unicode_indexer.json и tts.json."
        }
        val voiceDirs = root.walkTopDown().filter { directory ->
            directory.isDirectory && (directory.listFiles()?.any { child ->
                child.isFile && child.name.matches(Regex("[FM][1-5]\\.json"))
            } == true)
        }.toList()
        require(voiceDirs.size == 1) {
            "Не найдена единственная папка voice_styles с файлами F1–F5/M1–M5."
        }
        return ModelPaths(
            duration = exactlyOne("duration_predictor.tflite"),
            encoder = exactlyOne("text_encoder.tflite"),
            vector = exactlyOne("vector_estimator.tflite"),
            vocoder = exactlyOne("vocoder.tflite"),
            tokenizerDir = tokenizerDirs.single(),
            voiceStylesDir = voiceDirs.single(),
        )
    }

    private fun loadModels() {
        if (busy) return
        val root = File(filesDir, MODEL_FOLDER_NAME)
        if (!root.isDirectory) {
            setStatus("Сначала выберите и скопируйте папку моделей.")
            return
        }
        busy = true
        val previousHandle = nativeHandle
        nativeHandle = 0L
        setStatus("Загружаю LiteRT-графы на CPU. Первая загрузка может занять время…")
        thread(name = "supertonic-model-load") {
            val started = SystemClock.elapsedRealtime()
            try {
                // Release the previous handle even if Activity teardown happened
                // after nativeHandle was cleared but before this worker started.
                if (previousHandle != 0L) SupertonicSmokeBridge.nativeDestroy(previousHandle)
                if (destroyed) return@thread
                val paths = discoverModels(root)
                val created = SupertonicSmokeBridge.nativeCreate(
                    paths.duration.absolutePath,
                    paths.encoder.absolutePath,
                    paths.vector.absolutePath,
                    paths.vocoder.absolutePath,
                    paths.tokenizerDir.absolutePath,
                    paths.voiceStylesDir.absolutePath,
                    false,
                )
                check(created != 0L) { "Native model handle creation returned zero." }
                val elapsed = SystemClock.elapsedRealtime() - started
                val pssMb = Debug.getPss() / 1024.0
                runOnUiThread {
                    if (destroyed || isFinishing || isDestroyed) {
                        // The Activity may have been destroyed while nativeCreate ran.
                        // Release the newly-created registry handle instead of leaking it.
                        SupertonicSmokeBridge.nativeDestroy(created)
                        return@runOnUiThread
                    }
                    nativeHandle = created
                    busy = false
                    setStatus(
                        "Модели загружены на CPU.\n" +
                            "Время загрузки: " + elapsed + " ms\n" +
                            "PSS процесса: " + String.format(Locale.US, "%.1f", pssMb) + " MiB\n" +
                            "Частота PCM: 44 100 Hz"
                    )
                }
            } catch (error: Exception) {
                runOnUiThread {
                    if (destroyed || isFinishing || isDestroyed) return@runOnUiThread
                    busy = false
                    setStatus("Ошибка загрузки LiteRT: " + error.message)
                }
            }
        }
    }

    private fun synthesize() {
        if (busy) return
        val handle = nativeHandle
        if (handle == 0L) {
            setStatus("Сначала загрузите модели.")
            return
        }
        val text = input.text.toString().trim()
        if (text.isEmpty()) {
            setStatus("Введите текст для синтеза.")
            return
        }
        busy = true
        try {
            val generation = SupertonicSmokeBridge.nativeBeginRequest(handle)
            check(generation != 0L) { "Не удалось начать generation." }
            activeGeneration = generation
            setStatus("Синтезирую на CPU…")
            thread(name = "supertonic-synthesis") {
                var sampleCount = 0L
                var squareSum = 0.0
                var peak = 0.0f
                var finalChunks = 0
                val started = SystemClock.elapsedRealtimeNanos()
                var failure: String? = null
                try {
                    val callback = object : SupertonicSmokeBridge.PcmChunkCallback {
                        override fun onPcmChunk(samples: FloatArray, isFinal: Boolean) {
                            for (sample in samples) {
                                peak = max(peak, kotlin.math.abs(sample))
                                squareSum += sample.toDouble() * sample.toDouble()
                            }
                            sampleCount += samples.size
                            if (isFinal) finalChunks += 1
                        }
                    }
                    SupertonicSmokeBridge.nativeSynthesize(
                        handle, generation, text, "ru", callback
                    )
                } catch (error: Exception) {
                    failure = error.message ?: error.javaClass.simpleName
                }
                val elapsedMs = (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000L
                val rms = if (sampleCount > 0) kotlin.math.sqrt(squareSum / sampleCount) else 0.0
                val result = failure?.let { "Ошибка синтеза: " + it } ?: (
                    "Синтез завершён.\n" +
                        "Время: " + elapsedMs + " ms\n" +
                        "PCM: " + sampleCount + " samples (" + formatBytes(sampleCount * 4L) + ")\n" +
                        "Peak: " + String.format(Locale.US, "%.5f", peak) +
                        " · RMS: " + String.format(Locale.US, "%.5f", rms) + "\n" +
                        "Final chunks: " + finalChunks + "\n" +
                        "PSS процесса: " + String.format(Locale.US, "%.1f", Debug.getPss() / 1024.0) + " MiB"
                    )
                runOnUiThread {
                    if (destroyed || isFinishing || isDestroyed) return@runOnUiThread
                    busy = false
                    setStatus(result)
                }
            }
        } catch (error: Exception) {
            busy = false
            setStatus("Не удалось начать синтез: " + error.message)
        }
    }

    private fun cancelSynthesis() {
        val handle = nativeHandle
        val generation = activeGeneration
        if (handle == 0L || generation == 0L) {
            setStatus("Нет активного запроса.")
            return
        }
        SupertonicSmokeBridge.nativeCancelGeneration(handle, generation)
        setStatus("Запрошена отмена generation " + generation + ".")
    }

    private fun unloadModels() {
        if (busy) {
            setStatus("Сначала дождитесь окончания операции или отмените синтез.")
            return
        }
        val handle = nativeHandle
        if (handle != 0L) {
            SupertonicSmokeBridge.nativeDestroy(handle)
            nativeHandle = 0L
            activeGeneration = 0L
        }
        setStatus("Native handle освобождён. Файлы моделей остаются в приватной папке приложения.")
    }

    private fun measureTree(directory: DocumentFile): Long {
        if (!directory.isDirectory) return directory.length().coerceAtLeast(0L)
        return directory.listFiles().sumOf { child -> measureTree(child) }
    }

    private fun copyChildren(source: DocumentFile, destination: File) {
        for (child in source.listFiles()) {
            val name = child.name ?: error("У элемента выбранной папки отсутствует имя.")
            require(name != "." && name != ".." && '/' !in name && '\\' !in name) {
                "Недопустимое имя элемента в выбранной папке."
            }
            val target = File(destination, name)
            if (child.isDirectory) {
                check(target.mkdirs() || target.isDirectory) { "Не удалось создать " + target.name + "." }
                copyChildren(child, target)
            } else if (child.isFile) {
                contentResolver.openInputStream(child.uri)?.use { stream ->
                    FileOutputStream(target).use { output -> stream.copyTo(output) }
                } ?: error("Не удалось прочитать " + child.name + ".")
            }
        }
    }

    private fun formatBytes(bytes: Long): String =
        String.format(Locale.US, "%.1f MiB", bytes / (1024.0 * 1024.0))

    private fun setStatus(message: String) {
        if (::status.isInitialized) status.text = message
    }

    override fun onDestroy() {
        destroyed = true
        val handle = nativeHandle
        nativeHandle = 0L
        if (handle != 0L) {
            try {
                SupertonicSmokeBridge.nativeDestroy(handle)
            } catch (_: UnsatisfiedLinkError) {
                // Native libraries were never loaded.
            }
        }
        super.onDestroy()
    }
}
