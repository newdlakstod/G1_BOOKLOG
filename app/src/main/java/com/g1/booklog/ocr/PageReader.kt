package com.g1.booklog.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.android.gms.common.moduleinstall.InstallStatusListener
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate.InstallState
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.IOException

/** 책 사진을 읽어 글자를 찾는다. 인식은 기기 안에서만 하고 사진은 밖으로 보내지 않는다. */
object PageReader {

    /** 펼친 두 쪽의 작은 글자까지 읽히면서 메모리에 부담이 없는 크기 */
    private const val MAX_SIDE = 2800

    private fun pagesDir(context: Context) = File(context.cacheDir, "pages")

    /** 카메라 앱이 사진을 써 넣을 빈 파일. 지난 사진은 지운다. */
    fun newPhotoUri(context: Context): Uri {
        clearPhotos(context)
        val dir = pagesDir(context).apply { mkdirs() }
        val file = File(dir, "page_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun clearPhotos(context: Context) {
        pagesDir(context).listFiles()?.forEach { it.delete() }
    }

    suspend fun load(context: Context, uri: Uri): Bitmap = withContext(Dispatchers.IO) {
        fun open() = context.contentResolver.openInputStream(uri) ?: throw IOException("사진을 열 수 없습니다")

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, bounds) }
        val longSide = maxOf(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (longSide / (sample * 2) >= MAX_SIDE) sample *= 2
        val raw = open().use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: throw IOException("사진을 읽을 수 없습니다")

        val degrees = try {
            open().use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            }
        } catch (_: IOException) { 0f }

        val scale = minOf(1f, MAX_SIDE.toFloat() / maxOf(raw.width, raw.height))
        if (degrees == 0f && scale == 1f) raw
        else Bitmap.createBitmap(
            raw, 0, 0, raw.width, raw.height,
            Matrix().apply { postScale(scale, scale); postRotate(degrees) }, true
        )
    }

    private fun newRecognizer() = TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())

    /**
     * 한글 인식 모델을 준비한다. 앱 용량을 줄이려고 모델을 앱에 넣지 않고
     * Google Play 서비스가 처음 한 번 내려받게 한다. 그 뒤로는 인터넷이 없어도 된다.
     */
    suspend fun prepare(context: Context) {
        val recognizer = newRecognizer()
        try {
            val client = ModuleInstall.getClient(context)
            if (client.areModulesAvailable(recognizer).await().areModulesAvailable()) return
            val done = CompletableDeferred<Unit>()
            val listener = InstallStatusListener { update ->
                when (update.installState) {
                    InstallState.STATE_COMPLETED -> done.complete(Unit)
                    InstallState.STATE_FAILED, InstallState.STATE_CANCELED ->
                        done.completeExceptionally(IOException("인식 모델 설치 실패 ${update.errorCode}"))
                }
            }
            try {
                val request = ModuleInstallRequest.newBuilder().addApi(recognizer).setListener(listener).build()
                val response = client.installModules(request).await()
                if (!response.areModulesAlreadyInstalled()) withTimeout(120_000) { done.await() }
            } finally {
                client.unregisterListener(listener)
            }
        } finally {
            recognizer.close()
        }
    }

    suspend fun read(bitmap: Bitmap): PageText {
        val recognizer = newRecognizer()
        return try {
            val result = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
            withContext(Dispatchers.Default) {
                PageText(result.textBlocks.flatMap { it.lines }.map { line ->
                    line.elements.mapNotNull { element ->
                        val c = element.cornerPoints?.takeIf { it.size == 4 } ?: return@mapNotNull null
                        fun pt(i: Int) = Pt(c[i].x.toFloat(), c[i].y.toFloat())
                        OcrWord(element.text, pt(0), pt(1), pt(2), pt(3))
                    }
                })
            }
        } finally {
            recognizer.close()
        }
    }
}
