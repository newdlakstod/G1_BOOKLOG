package com.g1.booklog.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import com.g1.booklog.R
import com.g1.booklog.data.model.Book
import com.g1.booklog.ui.components.COVER_RATIO
import com.g1.booklog.ui.theme.Border
import com.g1.booklog.ui.theme.CoverColors
import com.g1.booklog.ui.theme.Forest
import com.g1.booklog.ui.theme.Surface
import com.g1.booklog.ui.theme.Track
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/** 위젯에 올릴 표지 그림. 크기가 달라도 같은 모습이도록 글자까지 한 장에 그린다 */
internal object WidgetCover {
    private const val W = 400
    private const val H = (W / COVER_RATIO).toInt()
    private const val LEFT = W * 0.14f

    private fun folder(context: Context) = File(context.filesDir, "widget_covers")
    fun clear(context: Context) { folder(context).deleteRecursively() }

    suspend fun of(context: Context, book: Book): Bitmap = draw { canvas ->
        val image = if (book.coverImageUrl.isEmpty()) null else load(context, book.coverImageUrl)
        if (image != null) fill(canvas, image)
        else {
            canvas.drawColor(CoverColors[book.title.hashCode().and(0x7FFFFFFF) % CoverColors.size].toArgb())
            write(canvas, book.title, W * 0.13f, Surface.toArgb(), W * 0.12f, bold = true)
            canvas.drawRect(LEFT, H * 0.74f, W * 0.92f, H * 0.74f + 3f, Paint().apply { color = Surface.copy(alpha = 0.4f).toArgb() })
        }
    }

    /** 나만의 문장은 정사각형 그림 하나로 보인다. 어두운 배경에서도 보이게 흰 바탕을 깐다 */
    suspend fun own(context: Context): Bitmap = draw(height = W) { canvas ->
        canvas.drawColor(android.graphics.Color.WHITE)
        context.getDrawable(R.drawable.quote_mark)?.apply { setBounds(0, 0, W, W); draw(canvas) }
    }

    suspend fun empty(): Bitmap = draw { canvas ->
        canvas.drawColor(Track.toArgb())
        write(canvas, "책을\n골라 주세요", W * 0.11f, Forest.toArgb(), H * 0.4f, bold = false)
        frame(canvas)
    }

    private suspend fun draw(height: Int = H, paint: suspend (Canvas) -> Unit): Bitmap {
        val flat = Bitmap.createBitmap(W, height, Bitmap.Config.ARGB_8888)
        paint(Canvas(flat))
        // 앱의 표지와 같은 정도로 네 모서리를 둥글린다
        return Bitmap.createBitmap(W, height, Bitmap.Config.ARGB_8888).also {
            Canvas(it).drawRoundRect(0f, 0f, W.toFloat(), height.toFloat(), W * 0.045f, W * 0.045f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = BitmapShader(flat, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            })
        }
    }

    private fun fill(canvas: Canvas, image: Bitmap) {
        val scale = maxOf(W.toFloat() / image.width, H.toFloat() / image.height)
        canvas.drawBitmap(image, Matrix().apply {
            setScale(scale, scale)
            postTranslate((W - image.width * scale) / 2, (H - image.height * scale) / 2)
        }, Paint(Paint.FILTER_BITMAP_FLAG))
    }

    private fun write(canvas: Canvas, text: String, size: Float, ink: Int, top: Float, bold: Boolean) {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            textSize = size
            typeface = Typeface.create(Typeface.SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, (W * 0.78f).toInt())
            .setMaxLines(5).setEllipsize(TextUtils.TruncateAt.END).setLineSpacing(0f, 1.1f)
            .setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED).build()
        canvas.save()
        canvas.translate(LEFT, top)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun frame(canvas: Canvas) = canvas.drawRoundRect(
        2f, 2f, W - 2f, H - 2f, W * 0.045f, W * 0.045f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4f; color = Border.toArgb() }
    )

    /** 한 번 받은 표지는 파일로 두어 인터넷이 없어도 그대로 보인다 */
    private suspend fun load(context: Context, url: String): Bitmap? {
        val file = File(folder(context), "${url.hashCode().toUInt()}.jpg")
        BitmapFactory.decodeFile(file.path)?.let { return it }
        val request = ImageRequest.Builder(context).data(url).allowHardware(false).size(W, H).build()
        val image = withTimeoutOrNull(6000) { context.imageLoader.execute(request).drawable?.toBitmap() } ?: return null
        try {
            file.parentFile?.mkdirs()
            val part = File(file.path + ".part")
            part.outputStream().use { image.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            part.renameTo(file)
        } catch (_: java.io.IOException) {}
        return image
    }
}
