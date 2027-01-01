package com.g1.booklog.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.g1.booklog.data.model.Sentence
import com.g1.booklog.ui.components.*
import com.g1.booklog.ui.theme.BookIcons
import com.g1.booklog.ui.theme.fieldColors
import com.g1.booklog.ui.viewmodel.BookViewModel
import java.text.SimpleDateFormat
import java.util.*

/** 책 없이 모은 나만의 문장 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SentencesScreen(viewModel: BookViewModel, onBack: () -> Unit, onCapture: () -> Unit) {
    val sentences by viewModel.sentences.collectAsState()
    // id가 0이면 새로 적는 문장
    var editing by remember { mutableStateOf<Sentence?>(null) }
    var deleting by remember { mutableStateOf<Sentence?>(null) }

    editing?.let { sentence ->
        SentenceDialog(
            sentence,
            onSave = { viewModel.saveSentence(it); editing = null },
            onDelete = { editing = null; deleting = sentence },
            onDismiss = { editing = null }
        )
    }
    deleting?.let { sentence ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("이 문장을 지울까요?") },
            text = { Text(sentence.text, maxLines = 4, overflow = TextOverflow.Ellipsis, fontFamily = FontFamily.Serif) },
            confirmButton = {
                TextButton(onClick = { viewModel.deleteSentence(sentence); deleting = null }) {
                    Text("지우기", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("취소") } }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("나만의 문장", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(BookIcons.Back, "뒤로", tint = MaterialTheme.colorScheme.primary) }
                },
                actions = {
                    IconButton(onClick = onCapture) {
                        Icon(BookIcons.Camera, "찍어서 모으기", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = { editing = Sentence(text = "") }) {
                        Icon(BookIcons.Add, "직접 적기", tint = MaterialTheme.colorScheme.primary)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        if (sentences.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding).padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    "책이 아니어도 좋아요.\n마음에 남은 글을 찍거나 적어서 모아 보세요.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
            return@Scaffold
        }
        val date = remember { SimpleDateFormat("yyyy.MM.dd", Locale.KOREA) }
        val entrance = rememberEntrance()
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(sentences, key = { _, it -> it.id }) { index, sentence ->
                Card(
                    onClick = { editing = sentence },
                    modifier = Modifier.riseIn(entrance, index).fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            sentence.text,
                            style = MaterialTheme.typography.bodyLarge,
                            fontFamily = FontFamily.Serif,
                            modifier = Modifier.quoteBar()
                        )
                        Text(
                            listOfNotNull(date.format(Date(sentence.createdAt)), sentence.page?.let { "${it}쪽" }).joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 10.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SentenceDialog(sentence: Sentence, onSave: (Sentence) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(sentence.text) }
    var page by remember { mutableStateOf(sentence.page?.toString().orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (sentence.id == 0L) "문장 적기" else "문장 고치기") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    text, { text = it }, colors = fieldColors(), shape = RoundedCornerShape(12.dp),
                    placeholder = { Text("마음에 남은 글") }, minLines = 3, maxLines = 8, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    page, { page = it.filter(Char::isDigit).take(4) }, colors = fieldColors(), shape = RoundedCornerShape(12.dp),
                    placeholder = { Text("쪽수 (없어도 돼요)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(sentence.copy(text = text.trim(), page = page.toIntOrNull())) },
                enabled = text.isNotBlank()
            ) { Text("저장") }
        },
        dismissButton = {
            Row {
                if (sentence.id != 0L) TextButton(onClick = onDelete) { Text("지우기", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("취소") }
            }
        }
    )
}
