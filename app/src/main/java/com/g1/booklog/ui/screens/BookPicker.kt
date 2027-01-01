package com.g1.booklog.ui.screens

import com.g1.booklog.R
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import com.g1.booklog.data.model.OWN_SENTENCES
import com.g1.booklog.ui.theme.fieldColors
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import com.g1.booklog.ui.theme.BookIcons
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

/** 문장을 담을 책. 화면이 저장 방식을 몰라도 되도록 필요한 것만 가진다. */
data class ShelfBook(
    val id: Long,
    val title: String,
    val author: String = "",
    val coverUrl: String = "",
    val reading: Boolean = false
)

/** 책 없이 담을 자리. 책 목록에 함께 넣으면 책처럼 고를 수 있다 */
internal val ownSentences = ShelfBook(OWN_SENTENCES, "나만의 문장", "책 없이 모으기")

@Composable
internal fun ShelfCover(book: ShelfBook, modifier: Modifier = Modifier) {
    if (book.id == OWN_SENTENCES) {
        Box(modifier.clip(RoundedCornerShape(4.dp)).background(Color.White), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.quote_mark), null, Modifier.fillMaxWidth().aspectRatio(1f))
        }
        return
    }
    Box(
        modifier.clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center
    ) {
        Text(book.title.take(1), color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.titleMedium)
        if (book.coverUrl.isNotEmpty()) AsyncImage(
            book.coverUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop
        )
    }
}

/** 책장에서 문장을 담을 책을 고른다. 읽는 중인 책이 먼저 나온다. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BookPickerSheet(
    books: List<ShelfBook>,
    chosen: Long?,
    onPick: (Long) -> Unit,
    onDismiss: () -> Unit,
    onAddBook: ((String) -> Unit)? = null
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background
    ) {
        BookPickerList("어디에 담을까요?", books, chosen, onPick, Modifier.fillMaxWidth().fillMaxHeight(0.75f).imePadding(), onAddBook)
    }
}

/** 찾아서 한 권을 고르는 목록 */
@Composable
internal fun BookPickerList(
    title: String,
    books: List<ShelfBook>,
    chosen: Long?,
    onPick: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onAddBook: ((String) -> Unit)? = null
) {
    var query by remember { mutableStateOf("") }
    val shown = remember(books, query) {
        val q = query.trim()
        books.filter { q.isEmpty() || it.title.contains(q, true) || it.author.contains(q, true) }
            .sortedByDescending { if (it.id == OWN_SENTENCES) 2 else if (it.reading) 1 else 0 }
    }
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 20.dp))
        OutlinedTextField(
            colors = fieldColors(),
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("제목이나 지은이") },
            leadingIcon = { Icon(BookIcons.Search, null) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)
        )
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(shown, key = { it.id }) { book ->
                Row(
                    Modifier.fillMaxWidth().clickable { onPick(book.id) }.padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ShelfCover(book, Modifier.size(38.dp, 54.dp))
                    Column(Modifier.weight(1f)) {
                        Text(book.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val note = listOfNotNull("읽는 중".takeIf { book.reading }, book.author.ifBlank { null })
                        if (note.isNotEmpty()) Text(
                            note.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (book.id == chosen) Icon(BookIcons.Check, "고른 책", tint = MaterialTheme.colorScheme.primary)
                }
            }
            val typed = query.trim()
            if (onAddBook != null && typed.isNotEmpty() && books.none { it.title == typed }) item {
                Row(
                    Modifier.fillMaxWidth().clickable { onAddBook(typed) }.padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(BookIcons.Add, null, tint = MaterialTheme.colorScheme.primary)
                    Text("'$typed' 책 새로 넣기", color = MaterialTheme.colorScheme.primary)
                }
            } else if (shown.isEmpty()) item {
                Text(
                    if (books.isEmpty()) "책장이 비어 있어요. 책을 먼저 추가해 주세요." else "찾는 책이 책장에 없어요.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp)
                )
            }
        }
    }
}

/** 쪽수를 적는 작은 칸 */
@Composable
internal fun PageField(
    value: String,
    onValueChange: (String) -> Unit,
    style: TextStyle,
    modifier: Modifier = Modifier,
    placeholder: String = "쪽수",
    contentPadding: PaddingValues = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
    background: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
    hintAlpha: Float = 0.45f
) {
    val ink = MaterialTheme.colorScheme.onSurface
    Row(
        modifier.clip(RoundedCornerShape(8.dp)).background(background)
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicTextField(
            value = value,
            onValueChange = { onValueChange(it.filter(Char::isDigit).take(4)) },
            singleLine = true,
            textStyle = style.copy(color = ink, textAlign = TextAlign.End),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier.widthIn(min = 36.dp).width(IntrinsicSize.Min).semantics { contentDescription = "쪽수" },
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterEnd) {
                    if (value.isEmpty()) Text(placeholder, style = style, color = ink.copy(alpha = hintAlpha), maxLines = 1, softWrap = false)
                    inner()
                }
            }
        )
        if (value.isNotEmpty()) Text("쪽", style = style, color = ink.copy(alpha = 0.6f), modifier = Modifier.padding(start = 2.dp))
    }
}
