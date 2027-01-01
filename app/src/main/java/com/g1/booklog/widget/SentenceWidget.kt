package com.g1.booklog.widget

import com.g1.booklog.ui.theme.Ivory
import androidx.compose.ui.graphics.toArgb
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.g1.booklog.MainActivity
import com.g1.booklog.R
import com.g1.booklog.data.model.OWN_SENTENCES

/** 나만의 문장 위젯. 배경 없이 따옴표만 보이고, 누르면 책 없이 문장을 찍는 화면을 연다 */
class SentenceWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        ids.forEach { manager.updateAppWidget(it, views(context, it)) }

    override fun onDeleted(context: Context, ids: IntArray) {
        prefs(context).edit().apply { ids.forEach { remove("light_$it") } }.apply()
    }

    companion object {
        private fun prefs(context: Context) = context.getSharedPreferences("widgets", Context.MODE_PRIVATE)

        /** [light]이면 어두운 배경화면에서 보이는 밝은 따옴표로 놓는다 */
        fun place(context: Context, id: Int, light: Boolean) {
            prefs(context).edit().putBoolean("light_$id", light).commit()
            AppWidgetManager.getInstance(context).updateAppWidget(id, views(context, id))
        }

        fun views(context: Context, id: Int) = RemoteViews(context.packageName, R.layout.widget_sentence).apply {
            if (prefs(context).getBoolean("light_$id", false)) setInt(R.id.widget_sentence, "setColorFilter", Ivory.toArgb())
            setOnClickPendingIntent(R.id.widget_sentence, openCapture(context, id, OWN_SENTENCES))
        }
    }
}

/** [key]에 담을 문장을 찍는 화면을 여는 동작. 책이면 등록한 때, 나만의 문장이면 [OWN_SENTENCES] */
internal fun openCapture(context: Context, id: Int, key: Long): PendingIntent = PendingIntent.getActivity(
    context, id,
    Intent(context, MainActivity::class.java)
        .setAction(MainActivity.ACTION_CAPTURE)
        .putExtra(MainActivity.EXTRA_BOOK, key)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
)
