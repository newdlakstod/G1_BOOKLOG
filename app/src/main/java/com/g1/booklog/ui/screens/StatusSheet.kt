package com.g1.booklog.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.g1.booklog.data.model.ReadingStatus
import com.g1.booklog.ui.components.riseIn
import com.g1.booklog.ui.theme.ink
import com.g1.booklog.ui.theme.wash

/** 책을 어느 칸에 꽂을지 한 번에 고르는 창 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StatusSheet(
    title: String,
    onPick: (ReadingStatus) -> Unit,
    onDismiss: () -> Unit,
    header: @Composable ColumnScope.() -> Unit = {}
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            header()
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 6.dp))
            ReadingStatus.entries.forEachIndexed { index, status ->
                Row(
                    Modifier.riseIn(index).fillMaxWidth().clip(MaterialTheme.shapes.medium).background(status.wash)
                        .clickable { onPick(status) }.padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(status.ink))
                    Column {
                        Text(status.label, style = MaterialTheme.typography.titleMedium, color = status.ink)
                        Text(
                            when (status) {
                                ReadingStatus.WANT_TO_READ -> "다음에 읽으려고 골라 둔 책"
                                ReadingStatus.READING -> "지금 읽고 있는 책"
                                ReadingStatus.COMPLETED -> "끝까지 읽은 책"
                            },
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}
