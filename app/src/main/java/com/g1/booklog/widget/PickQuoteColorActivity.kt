package com.g1.booklog.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.g1.booklog.R
import com.g1.booklog.ui.theme.BookLogTheme
import com.g1.booklog.ui.theme.Forest
import com.g1.booklog.ui.theme.Ivory

/** 나만의 문장 위젯을 놓을 때, 또는 놓은 뒤에 따옴표 색을 고르는 화면 */
class PickQuoteColorActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        // 고르지 않고 나가면 위젯을 놓지 않는다
        setResult(RESULT_CANCELED, result)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        enableEdgeToEdge()
        val dark = getSharedPreferences("booklog_prefs", MODE_PRIVATE).getBoolean("dark_theme", false)
        setContent {
            BookLogTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(
                        Modifier.safeDrawingPadding().padding(horizontal = 20.dp, vertical = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        Text("따옴표 색을 골라 주세요", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            listOf(false, true).forEach { light ->
                                Column(
                                    Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button) {
                                        SentenceWidget.place(applicationContext, id, light)
                                        setResult(RESULT_OK, result)
                                        finish()
                                    }.padding(bottom = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp))
                                            .background(if (light) Forest else Ivory)
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                                    ) {
                                        Image(
                                            painterResource(R.drawable.quote_mark), null, Modifier.fillMaxSize(),
                                            colorFilter = if (light) ColorFilter.tint(Ivory) else null
                                        )
                                    }
                                    Text(if (light) "밝은색" else "초록색", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        if (light) "어두운 배경화면에" else "밝은 배경화면에",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
