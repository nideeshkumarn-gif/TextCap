@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.textcap.app

import android.graphics.BitmapFactory
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.outlined.Check
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.TextField
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// --- Recent list (shown on the home screen when no document is open) -------------

@Composable
fun RecentList(
    entries: List<Entry>,
    onOpen: (Entry) -> Unit,
    onDelete: (Entry) -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    var toDelete by remember { mutableStateOf<Entry?>(null) }
    val shown = remember(entries, query) {
        if (query.isBlank()) entries else entries.filter {
            it.text.contains(query, ignoreCase = true) || it.kind.contains(query, ignoreCase = true)
        }
    }

    Column(modifier.fillMaxWidth()) {
        if (entries.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier
                            .size(96.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Outlined.DocumentScanner, null,
                            Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    Text("Nothing scanned yet", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Tap Scan or Gallery below. Crop, read, then format, summarise with AI or send to WhatsApp.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
            return@Column
        }

        TextField(
            value = query,
            onValueChange = { query = it },
            leadingIcon = { Icon(Icons.Outlined.Search, null) },
            placeholder = { Text("Search name, scan ID, word…") },
            singleLine = true,
            shape = CircleShape,
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
        )

        val groups = remember(shown) { shown.groupBy { dayLabel(it.updated) } }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            groups.forEach { (label, list) ->
                item(key = "h_$label") {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 6.dp, top = 8.dp)
                    )
                }
                items(list, key = { it.id }) { e ->
                    RecentRow(e, onClick = { onOpen(e) }, onDelete = { toDelete = e })
                }
            }
            if (shown.isEmpty()) item {
                Text(
                    "No matches",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }

    toDelete?.let { e ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Delete this item?") },
            text = { Text(e.title) },
            confirmButton = { TextButton(onClick = { onDelete(e); toDelete = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } }
        )
    }
}

private fun dayLabel(t: Long): String {
    val cal = java.util.Calendar.getInstance()
    fun dayNo(ms: Long): Long {
        cal.timeInMillis = ms
        return cal.get(java.util.Calendar.YEAR) * 400L + cal.get(java.util.Calendar.DAY_OF_YEAR)
    }
    val today = dayNo(System.currentTimeMillis())
    val d = dayNo(t)
    return when (today - d) {
        0L -> "Today"
        1L -> "Yesterday"
        else -> SimpleDateFormat("EEEE, d MMM", Locale.getDefault()).format(Date(t))
    }
}

@Composable
private fun RecentRow(e: Entry, onClick: () -> Unit, onDelete: () -> Unit) {
    val ctx = LocalContext.current
    val thumb = remember(e.thumb) {
        e.thumb?.let { runCatching { BitmapFactory.decodeFile(HistoryStore.thumbFile(ctx, it).path)?.asImageBitmap() }.getOrNull() }
    }
    val isAi = e.kind != "Scan" && e.kind != "Daily report"
    val preview = remember(e.text) {
        e.text.lineSequence().map { it.replace("*", "").trim() }.filter { it.isNotEmpty() }.drop(1).take(2).joinToString("  ")
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(60.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isAi) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                if (thumb != null) Image(thumb, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                else Icon(
                    if (isAi) Icons.Outlined.AutoAwesome else Icons.Outlined.Description, null,
                    tint = if (isAi) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    e.title, style = MaterialTheme.typography.titleSmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (preview.isNotEmpty()) Text(
                    preview, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = if (isAi) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                    ) {
                        Text(
                            e.kind,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isAi) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(e.updated)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.DeleteOutline, "Delete", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// --- AI: preview of exactly what will be sent ------------------------------------

@Composable
fun AiPreviewDialog(prompt: Prompt, masked: MaskResult, onSend: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(prompt.name) },
        text = {
            Column {
                Text(
                    if (prompt.mask)
                        "${masked.count} name(s)/ID(s) hidden. Only the text below goes to Gemini; " +
                            "they are put back on your phone afterwards. Check nothing identifying is left."
                    else "Masking is OFF for this prompt — the text is sent exactly as below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (prompt.mask) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.height(8.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)
                ) {
                    Text(
                        masked.text,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.verticalScroll(rememberScrollState()).padding(8.dp)
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onSend) { Text("Send to Gemini") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

// --- My prompts -------------------------------------------------------------------

@Composable
fun PromptsDialog(prompts: List<Prompt>, onChange: (List<Prompt>) -> Unit, onDismiss: () -> Unit) {
    var editing by remember { mutableStateOf<Prompt?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("My prompts") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                prompts.forEach { p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).clickable { editing = p }.padding(vertical = 8.dp)) {
                            Text(p.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                p.instruction.replace("\n", " "), maxLines = 2, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { editing = p }) { Icon(Icons.Outlined.Edit, "Edit") }
                        IconButton(onClick = { onChange(prompts - p) }) { Icon(Icons.Outlined.DeleteOutline, "Delete") }
                    }
                    HorizontalDivider()
                }
                TextButton(onClick = { editing = Prompt(HistoryStore.newId(), "", "", true) }) {
                    Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(6.dp)); Text("New prompt")
                }
                TextButton(onClick = { onChange(Prompt.DEFAULTS + prompts.filter { p -> Prompt.DEFAULTS.none { it.id == p.id } }) }) {
                    Text("Restore built-in prompts")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )

    editing?.let { p ->
        var name by remember(p) { mutableStateOf(p.name) }
        var instr by remember(p) { mutableStateOf(p.instruction) }
        var mask by remember(p) { mutableStateOf(p.mask) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (p.name.isEmpty()) "New prompt" else "Edit prompt") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(name, { name = it }, label = { Text("Button name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        instr, { instr = it },
                        label = { Text("What should the AI do with the text?") },
                        minLines = 5, modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(mask, { mask = it })
                        Text("Hide names & ID numbers before sending (recommended)", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank() && instr.isNotBlank(), onClick = {
                    val updated = p.copy(name = name.trim(), instruction = instr.trim(), mask = mask)
                    onChange(if (prompts.any { it.id == p.id }) prompts.map { if (it.id == p.id) updated else it } else prompts + updated)
                    editing = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } }
        )
    }
}

// --- Settings ---------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(prefs: AppPrefs, onBack: () -> Unit) {
    var apiKey by remember { mutableStateOf(prefs.apiKey) }
    var model by remember { mutableStateOf(prefs.model) }
    var autoDrive by remember { mutableStateOf(prefs.autoDrive) }
    var cropFirst by remember { mutableStateOf(prefs.cropFirst) }
    var layout by remember { mutableStateOf(prefs.layoutMode) }
    var slashWords by remember { mutableStateOf(prefs.slashWords) }
    var caps by remember { mutableStateOf(prefs.extraCaps) }
    var reportHeader by remember { mutableStateOf(prefs.reportHeader) }
    var reportFooter by remember { mutableStateOf(prefs.reportFooter) }
    var showKey by remember { mutableStateOf(false) }

    fun saveAndBack() {
        prefs.apiKey = apiKey; prefs.model = model; prefs.autoDrive = autoDrive
        prefs.cropFirst = cropFirst; prefs.extraCaps = caps
        prefs.reportHeader = reportHeader; prefs.reportFooter = reportFooter; prefs.layoutMode = layout; prefs.slashWords = slashWords
        OcrFixes.extraTerms = prefs.slashWordList()
        ReportFormatter.extraCaps = prefs.extraCapsSet()
        onBack()
    }
    androidx.activity.compose.BackHandler { saveAndBack() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = ::saveAndBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") } }
            )
        }
    ) { pad ->
        Column(
            Modifier.padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Section("Appearance")
            Text("Mode", style = MaterialTheme.typography.bodyLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { m ->
                    FilterChip(
                        selected = ThemeState.mode == m,
                        onClick = { ThemeState.mode = m; prefs.themeMode = m },
                        label = { Text(m.label) }
                    )
                }
            }
            Hint("Auto follows the phone's light/dark setting. Choose Dark for night use regardless of the phone.")
            Text("Colour theme", style = MaterialTheme.typography.bodyLarge)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                AppPalette.entries.forEach { pal ->
                    PaletteSwatch(pal, selected = ThemeState.palette == pal) {
                        ThemeState.palette = pal; prefs.palette = pal
                    }
                }
            }
            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) {
                Hint("Wallpaper colours need Android 12 or newer; Ink blue is used instead.")
            }

            Section("Scanning")
            SwitchRow("Crop each image before reading", cropFirst) { cropFirst = it }
            Text("Text layout after scanning", style = MaterialTheme.typography.bodyLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LayoutMode.entries.forEach { m ->
                    FilterChip(selected = layout == m, onClick = { layout = m }, label = { Text(m.label) })
                }
            }
            Hint("Paragraphs: joins printed lines (newspapers, letters). Keep lines: one printed line per line. " +
                "Keep layout: rebuilds rows and columns (tables, forms). You can also switch on the crop screen.")
            OutlinedTextField(
                slashWords, { slashWords = it },
                label = { Text("Extra words with \"/\" to repair") },
                placeholder = { Text("e.g. NB/SUB L/HAV") },
                modifier = Modifier.fillMaxWidth()
            )
            Hint("Common ones (DIL/SIL, M/O, F/O, PET/CT, NK/DVR, dates…) are already fixed automatically.")

            Section("Gemini AI")
            OutlinedTextField(
                apiKey, { apiKey = it },
                label = { Text("Gemini API key") },
                singleLine = true,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(if (showKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, "Show key")
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Hint("Get a key at aistudio.google.com → Get API key. Turn on billing (paid tier) before using patient data, so Google does not use it to improve its products.")
            OutlinedTextField(model, { model = it }, label = { Text("Model") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Hint("Default: ${AppPrefs.DEFAULT_MODEL} (always the latest Flash model).")

            Section("Google Drive")
            SwitchRow("Upload every AI result to Drive automatically", autoDrive) { autoDrive = it }
            Hint("Files go to the \"${DriveUploader.FOLDER_NAME}\" folder. You can also use Save → Google Drive on any document. The first upload asks you to choose your Google account.")

            Section("Daily report formatter")
            OutlinedTextField(
                reportHeader, { reportHeader = it },
                label = { Text("Start of report") },
                minLines = 6,
                modifier = Modifier.fillMaxWidth()
            )
            Hint("{SESSION} becomes MORNING or EVENING, {date} becomes the report date (e.g. 7 December 2026). " +
                "Fill the __ figures in the report before sending. Use *text* for bold.")
            OutlinedTextField(
                reportFooter, { reportFooter = it },
                label = { Text("End of report") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    reportHeader = ReportFormatter.DEFAULT_HEADER; reportFooter = ReportFormatter.DEFAULT_FOOTER
                }) { Text("Restore default texts") }
                TextButton(onClick = { reportHeader = ""; reportFooter = "" }) { Text("Don't add any") }
            }
            OutlinedTextField(
                caps, { caps = it },
                label = { Text("Extra words to keep in CAPITALS") },
                placeholder = { Text("e.g. CMH AFMC DGAFMS") },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun PaletteSwatch(pal: AppPalette, selected: Boolean, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(4.dp)
    ) {
        val fill = if (pal == AppPalette.Wallpaper)
            Brush.sweepGradient(listOf(Color(0xFFE8A0BF), Color(0xFF9EC2FF), Color(0xFFA8E6CF), Color(0xFFFFD59E), Color(0xFFE8A0BF)))
        else Brush.linearGradient(listOf(pal.seed, pal.seed))
        Box(
            Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(fill)
                .border(
                    width = if (selected) 3.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected) Icon(
                Icons.Outlined.Check, null,
                tint = if (pal == AppPalette.Wallpaper) Color.Black else Color.White
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(pal.label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun Section(text: String) =
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)

@Composable
private fun Hint(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onChange)
    }
}
