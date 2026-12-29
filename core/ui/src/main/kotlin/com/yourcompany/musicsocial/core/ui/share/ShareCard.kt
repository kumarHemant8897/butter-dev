package com.yourcompany.musicsocial.core.ui.share

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.yourcompany.musicsocial.core.designsystem.component.ArtworkTint
import com.yourcompany.musicsocial.core.domain.model.Song
import com.yourcompany.musicsocial.core.ui.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import com.yourcompany.musicsocial.core.designsystem.R as DesignR

/** Opens the phone's share menu with plain [text]. */
fun Context.shareText(text: String) {
    val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    openChooser(intent)
}

/**
 * Draws [song] as a picture and opens the phone's share menu with it, for stories and other chat
 * apps. The Apple Music link goes along as text: artwork may only be shown together with it.
 * If the picture cannot be made, only the text is shared.
 */
suspend fun Context.shareSongCard(song: Song) {
    val text = listOfNotNull(getString(R.string.share_song_text, song.title, song.artistNames), song.externalUrl).joinToString("\n")
    val picture = try {
        withContext(Dispatchers.IO) { save(drawSongCard(song)) }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
    if (picture == null) {
        shareText(text)
        return
    }
    val intent = Intent(Intent.ACTION_SEND)
        .setType("image/png")
        .putExtra(Intent.EXTRA_STREAM, picture)
        .putExtra(Intent.EXTRA_TEXT, text)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // The share menu's own preview needs the permission too; it reads it from the clip.
    intent.clipData = ClipData.newRawUri(null, picture)
    openChooser(intent)
}

private fun Context.openChooser(intent: Intent) {
    try {
        startActivity(Intent.createChooser(intent, null))
    } catch (_: ActivityNotFoundException) {
        // No app on the phone can receive it.
    }
}

/** One file, overwritten each time, so shared pictures never pile up. */
private fun Context.save(card: Bitmap): Uri {
    val file = File(File(cacheDir, "share").apply { mkdirs() }, "butter-song.png")
    file.outputStream().use { card.compress(Bitmap.CompressFormat.PNG, 100, it) }
    card.recycle()
    return FileProvider.getUriForFile(this, "$packageName.share", file)
}

private const val WIDTH = 1080
private const val HEIGHT = 1350
private const val MARGIN = 120f
private const val ART = WIDTH - 2 * MARGIN
private const val CORNER = 48f
private const val BACKGROUND = 0xFF0B0B0F.toInt()
private const val VIOLET = 0xFFA970FF.toInt()
private const val WHITE = 0xFFFFFFFF.toInt()
private const val GREY = 0xFFA1A1AA.toInt()

private suspend fun Context.drawSongCard(song: Song): Bitmap {
    val card = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(card)
    val tint = ArtworkTint.forKey(song.id)
    val start = tint.start.toArgb()
    val end = tint.end.toArgb()
    canvas.drawColor(BACKGROUND)
    canvas.drawRect(
        0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(),
        Paint().apply { shader = LinearGradient(0f, 0f, 0f, HEIGHT * 0.8f, start, BACKGROUND, Shader.TileMode.CLAMP) },
    )

    val cover = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val artwork = song.artworkUrl?.let { loadBitmap(it) }
    cover.shader = if (artwork != null) {
        // Fills the square and crops the longer side.
        val scale = ART / minOf(artwork.width, artwork.height)
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(MARGIN + (ART - artwork.width * scale) / 2, MARGIN + (ART - artwork.height * scale) / 2)
        }
        BitmapShader(artwork, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(matrix) }
    } else {
        LinearGradient(MARGIN, MARGIN, MARGIN + ART, MARGIN + ART, start, end, Shader.TileMode.CLAMP)
    }
    canvas.drawRoundRect(MARGIN, MARGIN, MARGIN + ART, MARGIN + ART, CORNER, CORNER, cover)

    val inter = ResourcesCompat.getFont(this, DesignR.font.inter) ?: Typeface.DEFAULT
    val bold = Typeface.create(inter, Typeface.BOLD)
    var y = MARGIN + ART + 56f
    y += canvas.drawText(song.title, bold, 60f, WHITE, maxLines = 2, top = y) + 12f
    canvas.drawText(song.artistNames, inter, 40f, GREY, maxLines = 1, top = y)
    canvas.drawText(getString(R.string.share_card_brand), bold, 36f, VIOLET, maxLines = 1, top = HEIGHT - 100f)
    return card
}

/** Returns the height used. */
private fun Canvas.drawText(text: String, font: Typeface, size: Float, color: Int, maxLines: Int, top: Float): Float {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = font
        textSize = size
        this.color = color
    }
    val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, ART.toInt())
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setMaxLines(maxLines)
        .setEllipsize(TextUtils.TruncateAt.END)
        .build()
    save()
    translate(MARGIN, top)
    layout.draw(this)
    restore()
    return layout.height.toFloat()
}

/** Null when it cannot be loaded; the card then shows the app's own gradient instead. */
private suspend fun Context.loadBitmap(url: String): Bitmap? {
    // Software bitmap: a hardware one cannot be drawn on this canvas.
    val request = ImageRequest.Builder(this).data(url).size(ART.toInt()).allowHardware(false).build()
    return (SingletonImageLoader.get(this).execute(request) as? SuccessResult)?.image?.toBitmap()
}
