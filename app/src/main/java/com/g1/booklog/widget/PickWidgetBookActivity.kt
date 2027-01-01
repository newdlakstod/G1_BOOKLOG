package com.g1.booklog.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.g1.booklog.data.database.BookDatabase
import com.g1.booklog.data.model.OWN_SENTENCES
import com.g1.booklog.ui.screens.BookPickerList
import com.g1.booklog.ui.screens.ownSentences
import com.g1.booklog.ui.screens.toShelfBook
import com.g1.booklog.ui.theme.BookLogTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** 위젯을 놓을 때, 또는 놓은 위젯의 책을 바꿀 때 고르는 화면 */
class PickWidgetBookActivity : ComponentActivity() {
    private var placing: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        // 고르지 않고 나가면 위젯을 놓지 않는다
        setResult(RESULT_CANCELED, result)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        enableEdgeToEdge()
        val flow = BookDatabase.getDatabase(applicationContext).bookDao().getAllBooks()
        val placed = BookWidget.keyOf(this, id)
        val dark = getSharedPreferences("booklog_prefs", MODE_PRIVATE).getBoolean("dark_theme", false)
        setContent {
            BookLogTheme(darkTheme = dark) {
                val books by remember { flow }.collectAsState(initial = emptyList())
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    BookPickerList(
                        title = "위젯에 무엇을 놓을까요?",
                        books = remember(books) { books.map { it.toShelfBook() } + ownSentences },
                        chosen = if (placed == OWN_SENTENCES) OWN_SENTENCES else books.firstOrNull { it.createdAt == placed }?.id,
                        onPick = { picked ->
                            val key = if (picked == OWN_SENTENCES) picked else books.first { it.id == picked }.createdAt
                            if (placing == null) placing = lifecycleScope.launch {
                                BookWidget.place(applicationContext, id, key)
                                setResult(RESULT_OK, result)
                                finish()
                            }
                        },
                        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(top = 24.dp)
                    )
                }
            }
        }
    }
}
