package com.g1.booklog.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.g1.booklog.ui.components.riseIn
import com.g1.booklog.ui.viewmodel.AuthViewModel
import com.g1.booklog.ui.viewmodel.BookViewModel
import kotlinx.coroutines.delay

@Composable
fun LoginScreen(authViewModel: AuthViewModel, bookViewModel: BookViewModel) {
    val context = LocalContext.current
    val message by authViewModel.message.collectAsState()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        authViewModel.handleSignInResult(result.data, onSuccess = { bookViewModel.autoRestore() })
    }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 32.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.weight(1f))
        OpeningBook(Modifier.size(180.dp, 120.dp))
        Spacer(Modifier.height(32.dp))
        Text("지독한책장", Modifier.riseIn(6), style = MaterialTheme.typography.displayMedium)
        Spacer(Modifier.height(10.dp))
        Text(
            "읽은 책과 밑줄 그은 문장을\n한곳에 모아 두세요", Modifier.riseIn(8), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.weight(1.2f))
        message?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
        }
        Button(
            onClick = { launcher.launch(authViewModel.getSignInIntent(context)) },
            modifier = Modifier.riseIn(9).widthIn(max = 420.dp).fillMaxWidth().height(56.dp),
            shape = MaterialTheme.shapes.large
        ) { Text("Google로 시작하기", style = MaterialTheme.typography.titleMedium) }
    }
}

/** 앱 아이콘처럼 책장이 한 장씩 부채꼴로 펼쳐진다 */
@Composable
private fun OpeningBook(modifier: Modifier) {
    val angles = listOf(-65f, -43f, -22f, 0f, 22f, 43f, 65f)
    val open = remember { angles.map { Animatable(0f) } }
    angles.indices.forEach { i ->
        LaunchedEffect(i) {
            delay(150L + 45L * i)
            open[i].animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 160f))
        }
    }
    val cover = MaterialTheme.colorScheme.primary
    val paper = MaterialTheme.colorScheme.inversePrimary
    Canvas(modifier) {
        val foot = Offset(size.width / 2, size.height)
        angles.forEachIndexed { i, angle ->
            val edge = i == 0 || i == angles.lastIndex
            val w = (if (edge) 13 else 7).dp.toPx()
            rotate(angle * open[i].value, foot) {
                drawRoundRect(
                    if (edge) cover else paper.copy(alpha = 0.55f),
                    Offset(foot.x - w / 2, foot.y - size.height * 0.92f), Size(w, size.height * 0.92f), CornerRadius(3.dp.toPx())
                )
            }
        }
    }
}
