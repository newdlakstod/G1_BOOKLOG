package com.g1.booklog.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarHalf
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.g1.booklog.data.model.ReadingStatus
import com.g1.booklog.ui.theme.QuoteStyle
import com.g1.booklog.ui.theme.ink
import com.g1.booklog.ui.theme.wash
import kotlinx.coroutines.launch

/** 모든 화면이 함께 쓰는 상단 바 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaperTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.background,
    titleAlpha: Float = 1f,
    actions: @Composable RowScope.() -> Unit = {}
) {
    TopAppBar(
        title = {
            Text(
                title,
                style = if (onBack == null) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = titleAlpha),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        navigationIcon = {
            if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로") }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = containerColor,
            navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
            actionIconContentColor = MaterialTheme.colorScheme.onBackground
        )
    )
}

/** 종이 한 장. 그림자 대신 얇은 테두리로 바탕과 나눈다. */
@Composable
fun PaperCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = MaterialTheme.shapes.large
    Column(
        modifier
            .then(if (onClick != null) Modifier.pressable() else Modifier)
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content
    )
}

/** 고른 칸으로 배경이 미끄러져 가는 선택 줄 */
@Composable
fun SlidingTabs(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    ink: Color = MaterialTheme.colorScheme.onPrimary,
    fill: Color = MaterialTheme.colorScheme.primary
) {
    val haptic = LocalHapticFeedback.current
    val fillNow by animateColorAsState(fill, label = "fill")
    BoxWithConstraints(
        modifier.fillMaxWidth().height(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        val cell = maxWidth / labels.size
        val x by animateDpAsState(cell * selected, spring(dampingRatio = 0.78f, stiffness = 380f), label = "slide")
        Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(x.roundToPx(), 0) }.width(cell).fillMaxHeight().padding(4.dp).clip(CircleShape).background(fillNow))
        Row(Modifier.fillMaxSize().selectableGroup()) {
            labels.forEachIndexed { index, label ->
                val color by animateColorAsState(
                    if (index == selected) ink else MaterialTheme.colorScheme.onSurfaceVariant, label = "ink"
                )
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(CircleShape).selectable(
                        selected = index == selected,
                        role = Role.Tab,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (index != selected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(index)
                    },
                    contentAlignment = Alignment.Center
                ) { Text(label, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1) }
            }
        }
    }
}

@Composable
fun StatusTabs(selected: ReadingStatus, onSelect: (ReadingStatus) -> Unit, modifier: Modifier = Modifier, counts: List<Int>? = null) {
    SlidingTabs(
        labels = ReadingStatus.entries.mapIndexed { i, s -> if (counts == null) s.label else "${s.label} ${counts[i]}" },
        selected = selected.ordinal,
        onSelect = { onSelect(ReadingStatus.entries[it]) },
        modifier = modifier,
        fill = selected.ink,
        ink = MaterialTheme.colorScheme.background
    )
}

@Composable
fun StatusPill(status: ReadingStatus, modifier: Modifier = Modifier) {
    Text(
        status.label,
        modifier.clip(CircleShape).background(status.wash).padding(horizontal = 8.dp, vertical = 2.dp),
        style = MaterialTheme.typography.labelSmall,
        color = status.ink
    )
}

/** 읽기만 하는 별점 */
@Composable
fun StarRatingDisplay(rating: Float, modifier: Modifier = Modifier, starSize: Dp = 16.dp) {
    Row(modifier.semantics { contentDescription = "별점 ${rating.toInt()}점" }) {
        repeat(5) { index ->
            Icon(
                when {
                    index < rating.toInt() -> Icons.Rounded.Star
                    index < rating -> Icons.Rounded.StarHalf
                    else -> Icons.Rounded.StarOutline
                },
                null, Modifier.size(starSize), tint = MaterialTheme.colorScheme.tertiary
            )
        }
    }
}

/** 누르면 그 별까지 차례로 튀어 오르는 별점. 같은 별을 다시 누르면 지운다. */
@Composable
fun StarRatingInput(rating: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val pops = remember { List(5) { Animatable(1f) } }
    Row(modifier) {
        repeat(5) { index ->
            val value = (index + 1).toFloat()
            Box(
                Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    val next = if (rating == value) 0f else value
                    onChange(next)
                    repeat(next.toInt()) { i ->
                        scope.launch {
                            kotlinx.coroutines.delay(45L * i)
                            pops[i].snapTo(0.6f)
                            pops[i].animateTo(1f, spring(dampingRatio = 0.38f, stiffness = 500f))
                        }
                    }
                }.semantics {
                    contentDescription = "별 ${index + 1}개"
                    stateDescription = if (index < rating) "채워짐" else "비어 있음"
                },
                contentAlignment = Alignment.Center
            ) {
                val tint by animateColorAsState(
                    if (index < rating) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline, label = "star"
                )
                Icon(
                    if (index < rating) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    null, Modifier.size(36.dp).scale(pops[index].value), tint = tint
                )
            }
        }
    }
}

/** 모은 문장 한 장 */
@Composable
fun QuoteCard(
    text: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    maxLines: Int = Int.MAX_VALUE,
    footer: @Composable RowScope.() -> Unit = {}
) {
    PaperCard(modifier, onClick) {
        Text("“", style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.height(28.dp))
        Text(text, style = QuoteStyle, color = MaterialTheme.colorScheme.onSurface, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), content = footer)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    body: String? = null,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    Column(modifier.riseIn().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(88.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer) }
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        if (body != null) {
            Spacer(Modifier.height(8.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        if (action != null) { Spacer(Modifier.height(24.dp)); action() }
    }
}

/** 되돌릴 수 없는 일을 묻는 창 */
@Composable
fun ConfirmDialog(title: String, body: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, danger: Boolean = true) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
        text = { Text(body) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirm, color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } }
    )
}

@Composable
fun BookLogSnackbarHost(hostState: SnackbarHostState) {
    SnackbarHost(hostState) { data -> Snackbar(data, shape = RoundedCornerShape(16.dp), actionColor = MaterialTheme.colorScheme.inversePrimary) }
}
