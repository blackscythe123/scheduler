package app.planner.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.planner.core.AppState
import app.planner.core.TimetableImport
import app.planner.core.Word
import app.planner.data.Repo
import app.planner.ui.kit.Button
import app.planner.ui.kit.ButtonKind
import app.planner.ui.kit.GlyphTap
import app.planner.ui.kit.LargeTitle
import app.planner.ui.kit.ScreenPadding
import app.planner.ui.kit.Secondary
import app.planner.ui.kit.Space
import app.planner.ui.kit.T
import app.planner.ui.theme.LocalGlass
import app.planner.ui.theme.Type
import app.planner.ui.theme.c
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Composable
fun ImportScreen(s: AppState, repo: Repo, nav: Nav) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun run(uri: Uri, pdf: Boolean) {
        busy = true; status = "Reading the timetable. This stays on your phone."
        scope.launch {
            val result = runCatching {
                val bmp = withContext(Dispatchers.IO) { if (pdf) renderPdf(ctx, uri) else decodeImage(ctx, uri) }
                val words = recognise(bmp)
                withContext(Dispatchers.Default) { TimetableImport.parse(words, s.week.periods, s.subjects) }
            }
            busy = false
            result.onSuccess { r ->
                if (r.daysFound == 0) status = "No timetable grid was found. Try a clearer, straight photo of the table with the day names visible."
                else {
                    Drafts.week = r.week.copy(days = s.week.days + r.week.days)
                    Drafts.subjects = s.subjects + r.subjects
                    Drafts.unsure = r.unsure
                    status = null
                    nav.go(Route.Editor)
                }
            }.onFailure {
                status = "That file could not be read. Try another PDF or a clearer photo, or edit the timetable by hand."
            }
        }
    }
    val pickPdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { u -> run(u, true) } }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { it?.let { u -> run(u, false) } }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = ScreenPadding) {
        item {
            GlyphTap("‹", "Back") { nav.back() }
            LargeTitle("Import timetable")
            T("Pick the timetable PDF or a photo of it. Planner reads the grid on your phone, then shows it for you to check before anything is saved.", Type.body)
            Space(16.dp)
            Button("Choose a PDF", Modifier.fillMaxWidth(), enabled = !busy) { pickPdf.launch(arrayOf("application/pdf")) }
            Space(8.dp)
            Button("Choose a photo", Modifier.fillMaxWidth(), ButtonKind.TINTED, enabled = !busy) { pickImage.launch("image/*") }
            Space(8.dp)
            Button("Edit by hand instead", Modifier.fillMaxWidth(), ButtonKind.PLAIN) { nav.go(Route.Editor) }
            Space(16.dp)
            status?.let { T(it, Type.body, if (busy) g.secondary.c else g.warnText.c, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            Space(16.dp)
            Secondary("Tips: day names (MON, TUE...) must be readable. Course codes like ICS1601 are matched to your subjects. Cells it is unsure of are marked Check.")
        }
    }
}

private fun renderPdf(ctx: Context, uri: Uri): Bitmap {
    val fd: ParcelFileDescriptor = ctx.contentResolver.openFileDescriptor(uri, "r")!!
    fd.use {
        PdfRenderer(it).use { r ->
            r.openPage(0).use { p ->
                val scale = 2400f / maxOf(p.width, p.height)
                val bmp = Bitmap.createBitmap((p.width * scale).toInt(), (p.height * scale).toInt(), Bitmap.Config.ARGB_8888)
                bmp.eraseColor(AColor.WHITE)
                p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                return bmp
            }
        }
    }
}

private fun decodeImage(ctx: Context, uri: Uri): Bitmap {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, opts) }
    var sample = 1
    while (maxOf(opts.outWidth, opts.outHeight) / sample > 3000) sample *= 2
    return ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })!! }
}

private suspend fun recognise(bmp: Bitmap): List<Word> = suspendCancellableCoroutine { cont ->
    val client = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    client.process(InputImage.fromBitmap(bmp, 0))
        .addOnSuccessListener { text ->
            val words = text.textBlocks.flatMap { b -> b.lines.flatMap { l -> l.elements } }.mapNotNull { e ->
                e.boundingBox?.let { Word(e.text, it.left, it.top, it.right, it.bottom) }
            }
            client.close(); cont.resume(words)
        }
        .addOnFailureListener { client.close(); cont.resumeWithException(it) }
}
