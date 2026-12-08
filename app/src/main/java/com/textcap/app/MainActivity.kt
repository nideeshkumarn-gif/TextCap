package com.textcap.app

import android.app.Activity
import androidx.compose.material3.AssistChip
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import android.content.ClipData
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.result.IntentSenderRequest
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.runtime.LaunchedEffect
import com.google.android.gms.auth.api.identity.Identity
import kotlinx.coroutines.delay
import java.io.ByteArrayOutputStream
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatAlignLeft
import androidx.compose.material.icons.automirrored.outlined.FormatAlignRight
import androidx.compose.material.icons.automirrored.outlined.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.outlined.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.FormatAlignCenter
import androidx.compose.material.icons.outlined.FormatAlignJustify
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.material.icons.outlined.FormatItalic
import androidx.compose.material.icons.outlined.FormatLineSpacing
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.FormatUnderlined
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TextSnippet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppPrefs(this).let { ThemeState.mode = it.themeMode; ThemeState.palette = it.palette }
        setContent { TextCapTheme { TextCapScreen() } }
    }
}

private const val DOCX_MIME =
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

private val FormatsSaver = Saver<List<ParaFormat>, String>(
    save = { DocLayout.formatsToString(it) },
    restore = { DocLayout.formatsFromString(it) }
)
private val SpansSaver = Saver<List<InlineSpan>, String>(
    save = { InlineSpans.encode(it) },
    restore = { InlineSpans.decode(it) }
)

/** One step of undo history. */
private class Snap(
    val field: TextFieldValue,
    val formats: List<ParaFormat>,
    val spans: List<InlineSpan>,
    val settings: DocSettings,
)

/** The word around [pos] (letters, digits, and a few joining characters), or null. */
private fun wordAt(text: String, pos: Int): IntRange? {
    fun isWord(c: Char) = c.isLetterOrDigit() || c == '\'' || c == '-' || c == '/' || c == '.'
    var a = pos.coerceIn(0, text.length)
    var b = a
    while (a > 0 && isWord(text[a - 1])) a--
    while (b < text.length && isWord(text[b])) b++
    while (b > a && (text[b - 1] == '.' || text[b - 1] == '-')) b--   // don't take trailing punctuation
    return if (b > a) a until b else null
}

private val SettingsSaver = Saver<DocSettings, String>(
    save = { it.encode() },
    restore = { DocSettings.decode(it) }
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TextCapScreen() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue("")) }
    var formats by rememberSaveable(stateSaver = FormatsSaver) { mutableStateOf(listOf(ParaFormat.Default)) }
    var settings by rememberSaveable(stateSaver = SettingsSaver) { mutableStateOf(DocSettings()) }
    var pages by rememberSaveable { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var pendingCameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var shareMenu by remember { mutableStateOf(false) }
    var saveMenu by remember { mutableStateOf(false) }

    val activity = context as Activity
    val prefs = remember {
        AppPrefs(context).also {
            ReportFormatter.extraCaps = it.extraCapsSet()
            OcrFixes.extraTerms = it.slashWordList()
        }
    }
    var entries by remember { mutableStateOf(HistoryStore.list(context)) }
    var entryId by rememberSaveable { mutableStateOf<String?>(null) }
    var entryKind by rememberSaveable { mutableStateOf("Scan") }
    var entryThumb by rememberSaveable { mutableStateOf<String?>(null) }
    var entryCreated by rememberSaveable { mutableStateOf(0L) }
    var cropQueue by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var cropTotal by remember { mutableIntStateOf(0) }
    var cropBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showPrompts by remember { mutableStateOf(false) }
    var aiMenu by remember { mutableStateOf(false) }
    var aiPending by remember { mutableStateOf<Pair<Prompt, MaskResult>?>(null) }
    var prompts by remember { mutableStateOf(prefs.prompts) }
    var pendingDrive by remember { mutableStateOf<Pair<String, ByteArray>?>(null) }
    var showFormat by rememberSaveable { mutableStateOf(false) }
    var layoutMode by remember { mutableStateOf(prefs.layoutMode) }
    var spans by rememberSaveable(stateSaver = SpansSaver) { mutableStateOf(emptyList<InlineSpan>()) }
    val undoStack = remember { mutableStateListOf<Snap>() }
    val redoStack = remember { mutableStateListOf<Snap>() }
    var lastEdit by remember { mutableStateOf(0L) }

    val text = field.text
    fun doc() = Doc(text, formats, spans)

    // --- Undo / redo ---------------------------------------------------------
    fun snap() = Snap(field, formats, spans, settings)
    fun restore(s: Snap) { field = s.field; formats = s.formats; spans = s.spans; settings = s.settings }
    fun checkpoint() {
        undoStack.add(snap())
        if (undoStack.size > 200) undoStack.removeAt(0)
        redoStack.clear()
    }
    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.add(snap())
        restore(undoStack.removeAt(undoStack.lastIndex))
        lastEdit = 0L
    }
    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.add(snap())
        restore(redoStack.removeAt(redoStack.lastIndex))
        lastEdit = 0L
    }
    fun resetHistory() { undoStack.clear(); redoStack.clear(); lastEdit = 0L }

    fun toast(msg: String) = scope.launch { snackbar.showSnackbar(msg) }

    fun refreshRecent() { entries = HistoryStore.list(context) }

    /** Saves the open document into the Recent list. */
    fun saveEntry() {
        if (field.text.isBlank()) return
        val id = entryId ?: HistoryStore.newId().also { entryId = it; entryCreated = System.currentTimeMillis() }
        HistoryStore.save(
            context, Entry(
                id, entryCreated.takeIf { it > 0 } ?: System.currentTimeMillis(), System.currentTimeMillis(),
                entryKind, field.text, DocLayout.formatsToString(formats), entryThumb,
                spans = InlineSpans.encode(spans)
            )
        )
        refreshRecent()
    }

    /** Closes the current document (it stays in Recent) and shows the home screen. */
    fun newDocument() {
        saveEntry()
        field = TextFieldValue("")
        formats = listOf(ParaFormat.Default)
        spans = emptyList()
        settings = DocSettings()
        resetHistory()
        pages = 0
        entryId = null; entryKind = "Scan"; entryThumb = null; entryCreated = 0L
    }

    fun openEntry(e: Entry) {
        saveEntry()
        val f = DocLayout.formatsFromString(e.formats)
        val lines = e.text.split('\n').size
        formats = List(lines) { f.getOrElse(it) { ParaFormat.Default } }
        field = TextFieldValue(e.text, TextRange(0))
        spans = InlineSpans.decode(e.spans)
        settings = DocSettings()
        resetHistory()
        entryId = e.id; entryKind = e.kind; entryThumb = e.thumb; entryCreated = e.created
        pages = 0
    }

    /** Opens AI / formatter output as a new document, keeping the source in Recent. */
    fun openAsNew(newText: String, kind: String) {
        saveEntry()
        val thumb = entryThumb
        entryId = HistoryStore.newId(); entryCreated = System.currentTimeMillis()
        entryKind = kind; entryThumb = thumb
        formats = List(newText.split('\n').size) { ParaFormat.Default }
        field = TextFieldValue(newText, TextRange(0))
        spans = emptyList()
        settings = DocSettings()
        resetHistory()
        saveEntry()
    }

    /** Updates the text and keeps the per-paragraph formatting aligned with it. */
    fun setField(newValue: TextFieldValue, inherit: Boolean = true) {
        if (newValue.text != field.text) {
            // Typing bursts separated by a pause become separate undo steps
            val now = System.currentTimeMillis()
            if (now - lastEdit > 1200) checkpoint()
            lastEdit = now
            spans = InlineSpans.adjust(spans, field.text, newValue.text)
        }
        formats = DocLayout.syncFormats(field.text, newValue.text, formats, inherit)
        field = newValue
    }

    /** Applies a whole-document change and offers Undo. */
    fun applyWithUndo(message: String, change: () -> Unit) {
        checkpoint()
        lastEdit = 0L
        change()
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar(message, actionLabel = "Undo", duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) undo()
        }
    }

    val selectedLines = DocLayout.lineRange(text, field.selection.min, field.selection.max)
    val current = formats.getOrElse(selectedLines.first) { ParaFormat.Default }

    fun formatParagraphs(transform: (ParaFormat) -> ParaFormat) {
        checkpoint(); lastEdit = 0L
        formats = formats.mapIndexed { i, f -> if (i in selectedLines) transform(f) else f }
    }

    /** Range that B / I / U act on: the selection, or the word under the cursor. */
    val inlineRange: IntRange? = if (!field.selection.collapsed) field.selection.min until field.selection.max
    else wordAt(text, field.selection.start)

    val inlineOn: Set<InlineStyle> = InlineStyle.entries.filter { st ->
        val r = inlineRange
        r != null && InlineSpans.covers(spans, st, r.first, r.last + 1)
    }.toSet()

    fun toggleInline(style: InlineStyle) {
        val r = inlineRange
        if (r == null) {
            // No word here: fall back to the whole paragraph
            formatParagraphs {
                when (style) {
                    InlineStyle.Bold -> it.copy(bold = !current.bold)
                    InlineStyle.Italic -> it.copy(italic = !current.italic)
                    InlineStyle.Underline -> it.copy(underline = !current.underline)
                }
            }
            return
        }
        checkpoint(); lastEdit = 0L
        spans = InlineSpans.toggle(spans, style, r.first, r.last + 1, text.length)
    }

    fun changeCase(mode: CaseMode) {
        val sel = field.selection
        if (sel.collapsed) {
            applyWithUndo("Whole text changed to ${mode.label}") {
                field = field.copy(text = DocLayout.changeCase(text, mode))
            }
        } else {
            val newText = text.substring(0, sel.min) +
                DocLayout.changeCase(text.substring(sel.min, sel.max), mode) +
                text.substring(sel.max)
            checkpoint(); lastEdit = 0L
            field = field.copy(text = newText)
        }
    }

    fun tidy() = applyWithUndo("Spacing tidied") {
        val tidied = DocLayout.tidy(text, formats)
        formats = tidied.formats
        spans = emptyList()
        field = TextFieldValue(tidied.text, TextRange(0))
    }

    fun appendText(raw: String) {
        val result = raw.lines().filter { it.isNotBlank() }.joinToString("\n")
        val newText = if (field.text.isBlank()) result else field.text.trimEnd() + "\n" + result
        setField(TextFieldValue(newText, TextRange(newText.length)), inherit = false)
        pages++
    }

    fun makeThumb(bmp: Bitmap) {
        if (entryThumb != null) return
        val id = entryId ?: HistoryStore.newId().also { entryId = it; entryCreated = System.currentTimeMillis() }
        entryThumb = runCatching { HistoryStore.saveThumb(context, id, bmp) }.getOrNull()
    }

    fun readBitmap(bmp: Bitmap, after: () -> Unit = {}) {
        scope.launch {
            busy = true
            try {
                val result = OcrEngine.recognize(bmp, layoutMode)
                makeThumb(bmp)
                if (result.isNotBlank()) appendText(result)
                else snackbar.showSnackbar("No text found in that image. Try a sharper, well-lit photo.")
                saveEntry()
            } catch (e: Exception) {
                snackbar.showSnackbar("Couldn't read the image: ${e.localizedMessage}")
            }
            busy = false
            after()
        }
    }

    fun processImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        if (prefs.cropFirst) {
            cropQueue = uris; cropTotal = uris.size
            return
        }
        scope.launch {
            runCatching { makeThumb(ImageUtils.load(context, uris.first(), 600)) }
            busy = true
            var found = 0
            for (uri in uris) {
                try {
                    val result = OcrEngine.recognize(context, uri, layoutMode)
                    if (result.isNotBlank()) {
                        appendText(result)
                        found++
                    }
                } catch (e: Exception) {
                    snackbar.showSnackbar("Couldn't read an image: ${e.localizedMessage}")
                }
            }
            busy = false
            saveEntry()
            if (found == 0) toast("No text found. Try a sharper, well-lit photo.")
        }
    }

    /** Reads the remaining queued images without cropping. */
    fun readQueueAsIs() {
        val rest = cropQueue
        cropQueue = emptyList(); cropBitmap = null
        scope.launch {
            busy = true
            for (uri in rest) {
                try {
                    val bmp = ImageUtils.load(context, uri)
                    makeThumb(bmp)
                    val r = OcrEngine.recognize(bmp, layoutMode)
                    if (r.isNotBlank()) appendText(r)
                } catch (e: Exception) {
                    snackbar.showSnackbar("Couldn't read an image: ${e.localizedMessage}")
                }
            }
            busy = false
            saveEntry()
        }
    }

    // Load the next image waiting to be cropped
    LaunchedEffect(cropQueue.firstOrNull()) {
        cropBitmap = null
        val next = cropQueue.firstOrNull() ?: return@LaunchedEffect
        cropBitmap = try {
            ImageUtils.load(context, next)
        } catch (e: Exception) {
            snackbar.showSnackbar("Couldn't open an image: ${e.localizedMessage}")
            cropQueue = cropQueue.drop(1)
            null
        }
    }

    // Keep the Recent copy up to date while editing
    LaunchedEffect(text, formats) {
        if (text.isBlank()) return@LaunchedEffect
        delay(1500)
        saveEntry()
    }

    // --- Google Drive --------------------------------------------------------
    fun doDriveUpload(token: String, item: Pair<String, ByteArray>) {
        scope.launch {
            try {
                DriveUploader.upload(context, token, item.first, DOCX_MIME, item.second)
                snackbar.showSnackbar("Saved to Google Drive › ${DriveUploader.FOLDER_NAME}")
            } catch (e: Exception) {
                snackbar.showSnackbar("Drive upload failed: ${e.localizedMessage}")
            }
        }
    }

    val driveAuthLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { res ->
        val item = pendingDrive
        pendingDrive = null
        if (res.resultCode == Activity.RESULT_OK && item != null) {
            try {
                val auth = Identity.getAuthorizationClient(activity).getAuthorizationResultFromIntent(res.data)
                val token = auth.accessToken
                if (token != null) doDriveUpload(token, item) else toast("Google Drive did not give permission")
            } catch (e: Exception) {
                toast("Google Drive sign-in failed: ${e.localizedMessage}")
            }
        } else toast("Google Drive sign-in cancelled")
    }

    fun uploadToDrive(d: Doc = doc(), kind: String = entryKind) {
        val bytes = ByteArrayOutputStream().also { Exporter.writeDocx(it, d, settings) }.toByteArray()
        val safeKind = kind.replace(Regex("[^A-Za-z0-9]+"), "-").trim('-')
        val name = "TextCap_${safeKind}_${SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(Date())}.docx"
        val item = name to bytes
        scope.launch {
            try {
                val r = DriveUploader.authorize(activity)
                val pi = r.pendingIntent
                if (r.hasResolution() && pi != null) {
                    pendingDrive = item
                    driveAuthLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                } else {
                    val token = r.accessToken
                    if (token != null) doDriveUpload(token, item) else snackbar.showSnackbar("Google Drive did not give permission")
                }
            } catch (e: Exception) {
                snackbar.showSnackbar("Google Drive: ${e.localizedMessage}")
            }
        }
    }

    // --- Gemini AI ------------------------------------------------------------
    fun startAi(prompt: Prompt) {
        if (prefs.apiKey.isBlank()) {
            scope.launch {
                val r = snackbar.showSnackbar("Add your Gemini API key in Settings first", actionLabel = "Settings")
                if (r == SnackbarResult.ActionPerformed) showSettings = true
            }
            return
        }
        val plain = DocLayout.plainText(text, formats)
        aiPending = prompt to (if (prompt.mask) Masker.mask(plain) else MaskResult(plain, emptyMap()))
    }

    fun runAi(prompt: Prompt, masked: MaskResult) {
        scope.launch {
            busy = true
            try {
                val answer = GeminiClient.generate(prefs.apiKey, prefs.model, prompt.instruction, masked.text)
                val restored = Masker.unmask(answer, masked.map)
                val newText = restored.trim() + "\n"
                openAsNew(newText, prompt.name)
                if (prefs.autoDrive) {
                    uploadToDrive(Doc(newText, List(newText.split('\n').size) { ParaFormat.Default }), prompt.name)
                }
                val r = snackbar.showSnackbar("Done — original scan kept in Recent", actionLabel = "Copy")
                if (r == SnackbarResult.ActionPerformed) {
                    clipboard.setText(AnnotatedString(restored.trim())); toast("Copied")
                }
            } catch (e: Exception) {
                snackbar.showSnackbar(e.localizedMessage ?: "Gemini request failed")
            }
            busy = false
        }
    }

    fun share(ext: String, mime: String, write: (OutputStream) -> Unit) {
        scope.launch {
            try {
                shareFile(context, ext, mime, write)
            } catch (e: Exception) {
                snackbar.showSnackbar("Share failed: ${e.localizedMessage}")
            }
        }
    }

    // --- Launchers -------------------------------------------------------
    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { ok ->
        val uri = pendingCameraUri
        if (ok && uri != null) processImages(listOf(uri))
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris -> processImages(uris) }

    fun saveWith(write: (Uri) -> Unit, label: String): (Uri?) -> Unit = { uri ->
        if (uri != null) scope.launch {
            try {
                withContext(Dispatchers.IO) { write(uri) }
                snackbar.showSnackbar("Saved as $label")
            } catch (e: Exception) {
                snackbar.showSnackbar("Save failed: ${e.localizedMessage}")
            }
        }
    }

    val saveTxtLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
        saveWith({ Exporter.writeTxt(context, it, doc()) }, "text file")
    )
    val saveDocxLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(DOCX_MIME),
        saveWith({ Exporter.writeDocx(context, it, doc(), settings) }, "Word document")
    )

    // --- UI --------------------------------------------------------------
    if (showSettings) {
        SettingsScreen(prefs) { showSettings = false; layoutMode = prefs.layoutMode }
        return
    }
    if (cropQueue.isNotEmpty()) {
        BackHandler { cropQueue = emptyList() }
        CropScreen(
            bitmap = cropBitmap,
            position = cropTotal - cropQueue.size + 1,
            total = cropTotal,
            onCropped = { bmp -> cropQueue = cropQueue.drop(1); readBitmap(bmp) },
            onUseAllAsIs = { readQueueAsIs() },
            onCancel = { cropQueue = emptyList() },
            layoutMode = layoutMode,
            onLayoutMode = { layoutMode = it; prefs.layoutMode = it },
        )
        return
    }
    BackHandler(enabled = text.isNotEmpty()) { newDocument() }
    val editing = text.isNotEmpty()
    val imeVisible = WindowInsets.isImeVisible

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            if (!editing) {
                // ---- Home header ----
                Row(
                    Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(start = 24.dp, end = 8.dp, top = 20.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "TextCap",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Scan · Format · Summarise",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                    }
                }
            } else {
                // ---- Editor top bar ----
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { newDocument() }) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back to Recent")
                        }
                    },
                    title = {
                        Column {
                            Text(entryKind, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                            Text(
                                if (pages > 0) "$pages image${if (pages == 1) "" else "s"} · saved" else "Saved automatically",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = { undo() }, enabled = undoStack.isNotEmpty()) {
                            Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = "Undo")
                        }
                        IconButton(onClick = { redo() }, enabled = redoStack.isNotEmpty()) {
                            Icon(Icons.AutoMirrored.Outlined.Redo, contentDescription = "Redo")
                        }
                        IconToggleButton(checked = showFormat, onCheckedChange = { showFormat = it }) {
                            Icon(Icons.Outlined.TextFields, contentDescription = "Formatting")
                        }
                        Box {
                            FilledTonalIconButton(onClick = { aiMenu = true }, enabled = !busy) {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = "AI")
                            }
                            DropdownMenu(expanded = aiMenu, onDismissRequest = { aiMenu = false }) {
                                MenuHeader("Offline")
                                DropdownMenuItem(
                                    text = { Text("Format daily report") },
                                    leadingIcon = { Icon(Icons.Outlined.Assignment, null) },
                                    onClick = {
                                        aiMenu = false
                                        applyWithUndo("Formatted as daily report") {
                                            // Bold shown as real bold (no asterisks); numbered titles underlined.
                                            // "Send to WhatsApp" / "Copy for WhatsApp" add the asterisks back.
                                            val (out, styled) = InlineSpans.fromWhatsApp(
                                                ReportFormatter.format(text, prefs.reportHeader, prefs.reportFooter)
                                            )
                                            formats = List(out.split('\n').size) { ParaFormat.Default }
                                            spans = styled
                                            field = TextFieldValue(out, TextRange(0))
                                            entryKind = "Daily report"
                                        }
                                    }
                                )
                                HorizontalDivider()
                                MenuHeader("Gemini AI")
                                prompts.forEach { p ->
                                    DropdownMenuItem(
                                        text = { Text(p.name) },
                                        leadingIcon = { Icon(Icons.Outlined.AutoAwesome, null) },
                                        onClick = { aiMenu = false; startAi(p) }
                                    )
                                }
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("My prompts…") },
                                    onClick = { aiMenu = false; showPrompts = true }
                                )
                            }
                        }
                        Spacer(Modifier.width(4.dp))
                    }
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (!imeVisible) {
                // ---- Floating dock ----
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    shape = RoundedCornerShape(32.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 4.dp,
                    shadowElevation = 10.dp,
                ) {
                    if (!editing) {
                        Row(
                            Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    val uri = newCameraUri(context)
                                    pendingCameraUri = uri
                                    cameraLauncher.launch(uri)
                                },
                                enabled = !busy,
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier.weight(1f).height(56.dp)
                            ) {
                                Icon(Icons.Outlined.CameraAlt, null)
                                Spacer(Modifier.width(8.dp))
                                Text("Scan", style = MaterialTheme.typography.titleSmall)
                            }
                            FilledTonalButton(
                                onClick = {
                                    galleryLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                enabled = !busy,
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier.weight(1f).height(56.dp)
                            ) {
                                Icon(Icons.Outlined.PhotoLibrary, null)
                                Spacer(Modifier.width(8.dp))
                                Text("Gallery", style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    } else {
                        Row(
                            Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            DockAction(Icons.Outlined.CameraAlt, "Add page", Modifier.weight(1f), enabled = !busy) {
                                val uri = newCameraUri(context)
                                pendingCameraUri = uri
                                cameraLauncher.launch(uri)
                            }
                            DockAction(Icons.Outlined.PhotoLibrary, "Gallery", Modifier.weight(1f), enabled = !busy) {
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                            DockAction(Icons.Outlined.ContentCopy, "Copy", Modifier.weight(1f)) {
                                clipboard.setText(AnnotatedString(DocLayout.plainText(text, formats)))
                                toast("Copied")
                            }
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                DockAction(Icons.Outlined.Share, "Share") { shareMenu = true }
                                DropdownMenu(expanded = shareMenu, onDismissRequest = { shareMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text("Send to WhatsApp") },
                                        leadingIcon = { Icon(Icons.Outlined.Share, null) },
                                        onClick = {
                                            shareMenu = false
                                            shareToWhatsApp(context, InlineSpans.whatsAppText(doc()))
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Copy for WhatsApp (keeps bold)") },
                                        leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
                                        onClick = {
                                            shareMenu = false
                                            clipboard.setText(AnnotatedString(InlineSpans.whatsAppText(doc())))
                                            toast("Copied — paste into WhatsApp")
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("As text message") },
                                        leadingIcon = { Icon(Icons.Outlined.Share, null) },
                                        onClick = {
                                            shareMenu = false
                                            shareText(context, DocLayout.plainText(text, formats))
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("As text file (.txt)") },
                                        leadingIcon = { Icon(Icons.Outlined.TextSnippet, null) },
                                        onClick = {
                                            shareMenu = false
                                            val d = doc()
                                            share("txt", "text/plain") { Exporter.writeTxt(it, d) }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("As Word file (.docx)") },
                                        leadingIcon = { Icon(Icons.Outlined.Description, null) },
                                        onClick = {
                                            shareMenu = false
                                            val d = doc()
                                            val s = settings
                                            share("docx", DOCX_MIME) { Exporter.writeDocx(it, d, s) }
                                        }
                                    )
                                }
                            }
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                DockAction(Icons.Outlined.Save, "Save") { saveMenu = true }
                                DropdownMenu(expanded = saveMenu, onDismissRequest = { saveMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text("Text file (.txt)") },
                                        leadingIcon = { Icon(Icons.Outlined.TextSnippet, null) },
                                        onClick = {
                                            saveMenu = false
                                            saveTxtLauncher.launch(defaultName("txt"))
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Word file (.docx)") },
                                        leadingIcon = { Icon(Icons.Outlined.Description, null) },
                                        onClick = {
                                            saveMenu = false
                                            saveDocxLauncher.launch(defaultName("docx"))
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Google Drive (Word)") },
                                        leadingIcon = { Icon(Icons.Outlined.CloudUpload, null) },
                                        onClick = {
                                            saveMenu = false
                                            uploadToDrive()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .imePadding()
                .fillMaxSize()
        ) {
            if (busy) LinearProgressIndicator(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(50))
            )

            if (!editing) {
                RecentList(
                    entries = entries,
                    onOpen = { openEntry(it) },
                    onDelete = { HistoryStore.delete(context, it); refreshRecent() },
                    modifier = Modifier.weight(1f)
                )
            } else {
                AnimatedVisibility(visible = showFormat) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        FormatToolbar(
                            current = current,
                            settings = settings,
                            onParagraph = ::formatParagraphs,
                            onCase = ::changeCase,
                            onSettings = { checkpoint(); lastEdit = 0L; settings = it },
                            onTidy = ::tidy,
                            inlineOn = inlineOn,
                            onInline = ::toggleInline,
                        )
                    }
                }
                val baseSp = MaterialTheme.typography.bodyLarge.fontSize.value
                val transformation = remember(formats, settings, baseSp, spans) {
                    FormattedTransformation(formats, settings, baseSp, spans)
                }
                // ---- Quick actions for selected text ----
                AnimatedVisibility(visible = !field.selection.collapsed) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssistChip(
                            onClick = {
                                val sel = field.selection
                                val newText = text.removeRange(sel.min, sel.max)
                                lastEdit = 0L
                                setField(TextFieldValue(newText, TextRange(sel.min)), inherit = false)
                            },
                            label = { Text("Delete") },
                            leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, Modifier.size(18.dp)) }
                        )
                        AssistChip(
                            onClick = { toggleInline(InlineStyle.Bold) },
                            label = { Text("Bold") },
                            leadingIcon = { Icon(Icons.Outlined.FormatBold, null, Modifier.size(18.dp)) }
                        )
                        AssistChip(
                            onClick = { toggleInline(InlineStyle.Italic) },
                            label = { Text("Italic") },
                            leadingIcon = { Icon(Icons.Outlined.FormatItalic, null, Modifier.size(18.dp)) }
                        )
                        AssistChip(
                            onClick = { toggleInline(InlineStyle.Underline) },
                            label = { Text("Underline") },
                            leadingIcon = { Icon(Icons.Outlined.FormatUnderlined, null, Modifier.size(18.dp)) }
                        )
                        AssistChip(
                            onClick = {
                                val sel = field.selection
                                clipboard.setText(AnnotatedString(text.substring(sel.min, sel.max)))
                                toast("Copied")
                            },
                            label = { Text("Copy") },
                            leadingIcon = { Icon(Icons.Outlined.ContentCopy, null, Modifier.size(18.dp)) }
                        )
                    }
                }
                // ---- The page ----
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 1.dp,
                    shadowElevation = 1.dp,
                ) {
                    BasicTextField(
                        value = field,
                        onValueChange = { setField(it) },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        visualTransformation = transformation,
                    )
                }
            }
        }
    }

    aiPending?.let { (prompt, masked) ->
        AiPreviewDialog(
            prompt = prompt,
            masked = masked,
            onSend = { aiPending = null; runAi(prompt, masked) },
            onDismiss = { aiPending = null }
        )
    }
    if (showPrompts) {
        PromptsDialog(
            prompts = prompts,
            onChange = { prompts = it; prefs.prompts = it },
            onDismiss = { showPrompts = false }
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear all text?") },
            text = { Text("This removes the extracted text so you can start a new document.") },
            confirmButton = {
                TextButton(onClick = {
                    field = TextFieldValue("")
                    formats = listOf(ParaFormat.Default)
                    spans = emptyList()
                    pages = 0
                    confirmClear = false
                }) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
            }
        )
    }
}

// --- Formatting toolbar ------------------------------------------------------

@Composable
private fun FormatToolbar(
    current: ParaFormat,
    settings: DocSettings,
    onParagraph: ((ParaFormat) -> ParaFormat) -> Unit,
    onCase: (CaseMode) -> Unit,
    onSettings: (DocSettings) -> Unit,
    onTidy: () -> Unit,
    inlineOn: Set<InlineStyle>,
    onInline: (InlineStyle) -> Unit,
) {
    var styleMenu by remember { mutableStateOf(false) }
    var caseMenu by remember { mutableStateOf(false) }
    var spacingMenu by remember { mutableStateOf(false) }

    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Paragraph style (Normal / Heading 1 / Heading 2)
        Box {
            TextButton(onClick = { styleMenu = true }) {
                Text(
                    when (current.kind) {
                        ParaKind.Normal -> "Normal"
                        ParaKind.Heading1 -> "Heading 1"
                        ParaKind.Heading2 -> "Heading 2"
                    }
                )
                Icon(Icons.Outlined.ArrowDropDown, null)
            }
            DropdownMenu(expanded = styleMenu, onDismissRequest = { styleMenu = false }) {
                ParaKind.entries.forEach { kind ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                kind.label,
                                style = when (kind) {
                                    ParaKind.Normal -> MaterialTheme.typography.bodyLarge
                                    ParaKind.Heading1 -> MaterialTheme.typography.titleLarge
                                    ParaKind.Heading2 -> MaterialTheme.typography.titleMedium
                                },
                                fontWeight = if (kind == ParaKind.Normal) null else FontWeight.Bold
                            )
                        },
                        leadingIcon = { CheckMark(current.kind == kind) },
                        onClick = {
                            styleMenu = false
                            // Headings are bold by default; turning back to normal text removes it.
                            onParagraph { it.copy(kind = kind, bold = kind != ParaKind.Normal) }
                        }
                    )
                }
            }
        }

        // Bold / italic / underline act on the selected text, or the word under the cursor
        ToolButton(Icons.Outlined.FormatBold, "Bold", current.bold || InlineStyle.Bold in inlineOn) {
            onInline(InlineStyle.Bold)
        }
        ToolButton(Icons.Outlined.FormatItalic, "Italic", current.italic || InlineStyle.Italic in inlineOn) {
            onInline(InlineStyle.Italic)
        }
        ToolButton(Icons.Outlined.FormatUnderlined, "Underline", current.underline || InlineStyle.Underline in inlineOn) {
            onInline(InlineStyle.Underline)
        }
        ToolDivider()

        ToolButton(Icons.AutoMirrored.Outlined.FormatAlignLeft, "Align left", current.align == Align.Left) {
            onParagraph { it.copy(align = Align.Left) }
        }
        ToolButton(Icons.Outlined.FormatAlignCenter, "Centre", current.align == Align.Center) {
            onParagraph { it.copy(align = Align.Center) }
        }
        ToolButton(Icons.AutoMirrored.Outlined.FormatAlignRight, "Align right", current.align == Align.Right) {
            onParagraph { it.copy(align = Align.Right) }
        }
        ToolButton(Icons.Outlined.FormatAlignJustify, "Justify", current.align == Align.Justify) {
            onParagraph { it.copy(align = Align.Justify) }
        }
        ToolDivider()

        ToolButton(Icons.AutoMirrored.Outlined.FormatListBulleted, "Bullets", current.list == ListKind.Bullet) {
            val v = if (current.list == ListKind.Bullet) ListKind.None else ListKind.Bullet
            onParagraph { it.copy(list = v) }
        }
        ToolButton(Icons.Outlined.FormatListNumbered, "Numbering", current.list == ListKind.Number) {
            val v = if (current.list == ListKind.Number) ListKind.None else ListKind.Number
            onParagraph { it.copy(list = v) }
        }
        ToolButton(Icons.AutoMirrored.Outlined.FormatIndentDecrease, "Decrease indent", enabled = current.level > 0) {
            onParagraph { it.copy(level = (it.level - 1).coerceAtLeast(0)) }
        }
        ToolButton(
            Icons.AutoMirrored.Outlined.FormatIndentIncrease, "Increase indent / sub-point",
            enabled = current.level < MAX_LEVEL
        ) {
            onParagraph { it.copy(level = (it.level + 1).coerceAtMost(MAX_LEVEL)) }
        }
        ToolDivider()

        // Capitalisation
        Box {
            TextButton(onClick = { caseMenu = true }) { Text("Aa") }
            DropdownMenu(expanded = caseMenu, onDismissRequest = { caseMenu = false }) {
                Text(
                    "Selected text, or whole text if nothing is selected",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
                CaseMode.entries.forEach { mode ->
                    DropdownMenuItem(
                        text = { Text(mode.label) },
                        onClick = { caseMenu = false; onCase(mode) }
                    )
                }
            }
        }

        // Line & paragraph spacing
        Box {
            ToolButton(Icons.Outlined.FormatLineSpacing, "Spacing") { spacingMenu = true }
            DropdownMenu(expanded = spacingMenu, onDismissRequest = { spacingMenu = false }) {
                MenuHeader("Line spacing")
                LineSpacing.entries.forEach { ls ->
                    DropdownMenuItem(
                        text = { Text(ls.label) },
                        leadingIcon = { CheckMark(settings.lineSpacing == ls) },
                        onClick = { onSettings(settings.copy(lineSpacing = ls)) }
                    )
                }
                HorizontalDivider()
                MenuHeader("Space between paragraphs")
                ParaSpacing.entries.forEach { ps ->
                    DropdownMenuItem(
                        text = { Text(ps.label) },
                        leadingIcon = { CheckMark(settings.paraSpacing == ps) },
                        onClick = { onSettings(settings.copy(paraSpacing = ps)) }
                    )
                }
            }
        }

        // Auto tidy
        TextButton(onClick = onTidy) {
            Icon(Icons.Outlined.AutoFixHigh, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Auto-tidy")
        }
    }
}

@Composable
private fun ToolButton(
    icon: ImageVector,
    label: String,
    selected: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    IconToggleButton(
        checked = selected,
        onCheckedChange = { onClick() },
        enabled = enabled,
        colors = IconButtonDefaults.iconToggleButtonColors(
            checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
            checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    ) { Icon(icon, contentDescription = label) }
}

@Composable
private fun ToolDivider() {
    VerticalDivider(Modifier.height(24.dp).padding(horizontal = 4.dp))
}

@Composable
private fun CheckMark(visible: Boolean) {
    if (visible) Icon(Icons.Outlined.Check, null) else Spacer(Modifier.size(24.dp))
}

@Composable
private fun MenuHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

// --- Other UI ------------------------------------------------------------------

@Composable
private fun EmptyState(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Outlined.DocumentScanner,
                contentDescription = null,
                modifier = Modifier.size(72.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(16.dp))
            Text("Capture text from any page", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text(
                "Take a photo or pick images. Each new image is added below the last, " +
                    "so you can scan several pages into one document.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun DockAction(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            icon, contentDescription = label,
            tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        )
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SmallAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledTonalIconButton(onClick = onClick) { Icon(icon, contentDescription = label) }
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

private fun newCameraUri(context: Context): Uri {
    val dir = File(context.cacheDir, "images").apply { mkdirs() }
    // Clean up old captures
    dir.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 86_400_000) it.delete() }
    val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

private fun defaultName(ext: String): String {
    val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
    return "TextCap_$stamp.$ext"
}

private fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, "Share text"))
}

/** Opens WhatsApp (or WhatsApp Business) with the text ready to send; falls back to the share sheet. */
private fun shareToWhatsApp(context: Context, text: String) {
    for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            setPackage(pkg)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        try {
            context.startActivity(send); return
        } catch (_: android.content.ActivityNotFoundException) { }
    }
    shareText(context, text)
}

/** Writes the document to a temporary file and opens the share sheet for it. */
private suspend fun shareFile(context: Context, ext: String, mime: String, write: (OutputStream) -> Unit) {
    val file = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        // Remove old shared files (kept for an hour so the receiving app can finish reading)
        dir.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 3_600_000) it.delete() }
        File(dir, defaultName(ext)).also { f -> f.outputStream().use(write) }
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, file.nameWithoutExtension)
        clipData = ClipData.newRawUri(file.name, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Share ${if (ext == "docx") "Word file" else "text file"}"))
}
