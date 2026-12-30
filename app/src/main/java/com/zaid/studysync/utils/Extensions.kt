package com.zaid.studysync.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import android.util.Patterns
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min

fun String.isValidEmail(): Boolean {
    return Patterns.EMAIL_ADDRESS.matcher(this).matches()
}

fun String.isValidPassword(): Boolean {
    return this.length >= 6
}

/**
 * Extracts an 11-character YouTube video ID from common YouTube URL formats:
 * watch?v=ID, youtu.be/ID, m.youtube.com/watch?v=ID, /shorts/ID, /live/ID, /embed/ID.
 */
fun String.extractYouTubeVideoId(): String? {
    val cleaned = trim().replace("\n", "").replace("\r", "")
    if (cleaned.isEmpty()) return null

    val withScheme = if (cleaned.startsWith("http://", ignoreCase = true) ||
        cleaned.startsWith("https://", ignoreCase = true)
    ) {
        cleaned
    } else {
        "https://$cleaned"
    }

    val uri = try {
        Uri.parse(withScheme)
    } catch (_: Exception) {
        return null
    }

    val host = uri.host?.lowercase()?.removePrefix("www.") ?: return null
    val isYouTubeHost = host == "youtu.be" ||
        host == "youtube.com" ||
        host == "m.youtube.com" ||
        host == "music.youtube.com" ||
        host == "youtube-nocookie.com"
    if (!isYouTubeHost) return null

    val candidate: String? = if (host == "youtu.be") {
        uri.pathSegments.firstOrNull()
    } else {
        val vParam = uri.getQueryParameter("v")
        if (!vParam.isNullOrBlank()) {
            vParam
        } else {
            val segments = uri.pathSegments
            val markerIndex = segments.indexOfFirst {
                it.equals("shorts", true) ||
                    it.equals("live", true) ||
                    it.equals("embed", true) ||
                    it.equals("v", true)
            }
            if (markerIndex >= 0 && markerIndex + 1 < segments.size) {
                segments[markerIndex + 1]
            } else {
                null
            }
        }
    }

    val id = candidate?.trim()?.take(11)
    return if (id != null && Regex("^[A-Za-z0-9_-]{11}$").matches(id) &&
        (candidate == id || candidate.startsWith(id))
    ) {
        id
    } else {
        null
    }
}

fun extractInitials(fullName: String): String {
    val parts = fullName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> "S"
        parts.size == 1 -> parts[0].take(1).uppercase()
        else -> "${parts.first().take(1)}${parts.last().take(1)}".uppercase()
    }
}

fun createInitialsBitmap(name: String, sizePx: Int = 160): Bitmap {
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#4F46E5")
        style = Paint.Style.FILL
    }
    canvas.drawRect(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), bgPaint)

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = sizePx * 0.40f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val textY = (canvas.height / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f)
    canvas.drawText(extractInitials(name), canvas.width / 2f, textY, textPaint)
    return bitmap
}

fun ImageView.loadProfileAvatar(photoBase64: String, name: String) {
    setPadding(0, 0, 0, 0)
    scaleType = ImageView.ScaleType.CENTER_CROP
    if (photoBase64.isNotBlank()) {
        val decoded = try {
            val bytes = Base64.decode(photoBase64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
        if (decoded != null) {
            setImageBitmap(decoded)
            return
        }
    }
    setImageBitmap(createInitialsBitmap(name))
}

/**
 * Decodes, EXIF-rotates, center-crops to square, resizes to 256x256, and JPEG-compresses
 * an image URI into a Base64 string safe for Firestore (< 300,000 chars).
 * Must be called off the main thread.
 */
fun Context.encodeImageToBase64(uri: Uri): String? {
    return try {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

        var sampleSize = 1
        val minDim = min(boundsOpts.outWidth, boundsOpts.outHeight)
        while (minDim / sampleSize > 512) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        var decoded = contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val orientation = contentResolver.openInputStream(uri)?.use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } ?: ExifInterface.ORIENTATION_NORMAL

        val rotationDegrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (rotationDegrees != 0f) {
            val matrix = Matrix().apply { postRotate(rotationDegrees) }
            val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (rotated != decoded) decoded.recycle()
            decoded = rotated
        }

        val cropSize = min(decoded.width, decoded.height)
        val xOffset = (decoded.width - cropSize) / 2
        val yOffset = (decoded.height - cropSize) / 2
        val squared = Bitmap.createBitmap(decoded, xOffset, yOffset, cropSize, cropSize)
        if (squared != decoded) decoded.recycle()

        val scaled = Bitmap.createScaledBitmap(squared, 256, 256, true)
        if (scaled != squared) squared.recycle()

        val output = ByteArrayOutputStream()
        var quality = 80
        var encoded: String
        do {
            output.reset()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, output)
            encoded = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
            quality -= 15
        } while (encoded.length > Constants.MAX_PHOTO_BASE64_LENGTH && quality >= 35)

        scaled.recycle()
        if (encoded.length <= Constants.MAX_PHOTO_BASE64_LENGTH) encoded else null
    } catch (_: Exception) {
        null
    }
}

fun View.applySystemBarsInsets(
    applyTop: Boolean = true,
    applyBottom: Boolean = true,
    includeIme: Boolean = false
) {
    val initialLeft = paddingLeft
    val initialTop = paddingTop
    val initialRight = paddingRight
    val initialBottom = paddingBottom

    ViewCompat.setOnApplyWindowInsetsListener(this) { view, windowInsets ->
        val bars = windowInsets.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
        )
        val ime = if (includeIme) {
            windowInsets.getInsets(WindowInsetsCompat.Type.ime())
        } else {
            androidx.core.graphics.Insets.NONE
        }
        val topInset = if (applyTop) bars.top else 0
        val bottomInset = if (applyBottom) max(bars.bottom, ime.bottom) else 0
        view.setPadding(
            initialLeft + bars.left,
            initialTop + topInset,
            initialRight + bars.right,
            initialBottom + bottomInset
        )
        windowInsets
    }
    requestApplyInsetsWhenAttached()
}

fun View.applyBottomHeightSystemInsets() {
    val initialHeight = layoutParams.height
    val initialBottomPadding = paddingBottom
    ViewCompat.setOnApplyWindowInsetsListener(this) { view, windowInsets ->
        val bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
        view.setPadding(paddingLeft, paddingTop, paddingRight, initialBottomPadding + bars.bottom)
        if (initialHeight > 0) {
            val lp = view.layoutParams
            if (lp.height != initialHeight + bars.bottom) {
                lp.height = initialHeight + bars.bottom
                view.layoutParams = lp
            }
        }
        windowInsets
    }
    requestApplyInsetsWhenAttached()
}

fun View.requestApplyInsetsWhenAttached() {
    if (isAttachedToWindow) {
        ViewCompat.requestApplyInsets(this)
    } else {
        addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                v.removeOnAttachStateChangeListener(this)
                ViewCompat.requestApplyInsets(v)
            }

            override fun onViewDetachedFromWindow(v: View) = Unit
        })
    }
}
