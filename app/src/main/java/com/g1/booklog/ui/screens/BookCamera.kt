package com.g1.booklog.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Size
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.g1.booklog.ocr.PageReader

/**
 * 책을 찍는 화면. 휴대폰의 카메라 앱은 마지막에 쓴 렌즈(셀카 등)로 열리고 앱에서 바꿀 수 없어,
 * 늘 후면 카메라로 시작하도록 직접 띄운다.
 */
@Composable
internal fun BookCamera(
    onPhoto: (Uri) -> Unit,
    onGallery: () -> Unit,
    galleryMissing: Boolean,
    /** 고르거나 찍은 사진을 여는 중 */
    opening: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    fun allowed() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED

    var granted by remember { mutableStateOf(allowed()) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) permission.launch(Manifest.permission.CAMERA) }
    // 설정에서 허용하고 돌아온 경우
    LifecycleResumeEffect(Unit) {
        granted = allowed()
        onPauseOrDispose { }
    }

    Column(modifier.background(CaptureBlack)) {
        var problem by remember { mutableStateOf<String?>(null) }
        var shooting by remember { mutableStateOf(false) }
        val taking = shooting || opening
        var torch by remember { mutableStateOf(false) }
        var hasTorch by remember { mutableStateOf(false) }
        val controller = remember {
            LifecycleCameraController(context).apply {
                cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
                setEnabledUseCases(CameraController.IMAGE_CAPTURE)
                // 글자를 읽는 데 넉넉한 크기까지만 찍어, 찍고 나서 기다리는 시간을 줄인다
                imageCaptureMode = ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
                imageCaptureResolutionSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        ResolutionStrategy(Size(2800, 2100), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                    )
                    .build()
            }
        }

        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            // 사진과 같은 3:4 비율로 보여 주어, 프레임에 보이는 그대로 찍힌다
            Box(
                Modifier.padding(horizontal = 12.dp).aspectRatio(3f / 4f).clip(RoundedCornerShape(24.dp))
                    .background(Color.White.copy(alpha = 0.06f)),
                contentAlignment = Alignment.Center
            ) {
                if (granted) {
                    val owner = LocalLifecycleOwner.current
                    DisposableEffect(owner) {
                        controller.initializationFuture.addListener({
                            try {
                                if (controller.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                                    controller.bindToLifecycle(owner)
                                    hasTorch = controller.cameraInfo?.hasFlashUnit() == true
                                } else {
                                    problem = "후면 카메라를 찾지 못했어요.\n갤러리에서 사진을 골라 주세요."
                                }
                            } catch (_: Exception) {
                                problem = "카메라를 열지 못했어요.\n갤러리에서 사진을 골라 주세요."
                            }
                        }, ContextCompat.getMainExecutor(context))
                        onDispose { controller.unbind() }
                    }
                    AndroidView(
                        factory = {
                            PreviewView(it).apply {
                                scaleType = PreviewView.ScaleType.FILL_CENTER
                                // 둥근 모서리로 잘리도록 TextureView를 쓴다
                                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                this.controller = controller
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    BookFrame(snapped = taking)
                    val flash by animateFloatAsState(
                        if (taking) 0.55f else 0f, tween(if (taking) 60 else 320), label = "flash"
                    )
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = flash }.background(Color.White))
                    Text(
                        if (shooting) "그대로 잠깐만요" else "책 한 쪽을 프레임에 맞춰 주세요",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 44.dp)
                            .clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                        Text("책을 찍으려면 카메라 권한이 필요해요.", color = Color.White, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null)
                                )
                            )
                        }) { Text("설정에서 허용하기") }
                    }
                }
                (if (galleryMissing) "갤러리를 열 수 없어요." else problem)?.let {
                    Text(
                        it, color = Color.White, textAlign = TextAlign.Center,
                        modifier = Modifier.clip(RoundedCornerShape(16.dp))
                            .background(Color.Black.copy(alpha = 0.7f)).padding(16.dp)
                    )
                }
            }
        }

        val view = LocalView.current
        fun take() {
            if (taking) return
            shooting = true
            problem = null
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            val file = PageReader.newPhotoFile(context)
            try {
                controller.takePicture(
                    ImageCapture.OutputFileOptions.Builder(file).build(),
                    ContextCompat.getMainExecutor(context),
                    object : ImageCapture.OnImageSavedCallback {
                        override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                            shooting = false
                            onPhoto(Uri.fromFile(file))
                        }
                        override fun onError(e: ImageCaptureException) {
                            shooting = false
                            problem = "사진을 찍지 못했어요. 다시 눌러 주세요."
                        }
                    }
                )
            } catch (_: IllegalStateException) {
                shooting = false
                problem = "카메라가 아직 준비되지 않았어요."
            }
        }

        Row(
            Modifier.fillMaxWidth().height(128.dp).padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                Modifier.width(72.dp).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onGallery).padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Default.PhotoLibrary, null, tint = Color.White, modifier = Modifier.size(28.dp))
                Spacer(Modifier.height(4.dp))
                Text("갤러리", color = Color.White, style = MaterialTheme.typography.labelMedium)
            }
            val touch = remember { MutableInteractionSource() }
            val pressed by touch.collectIsPressedAsState()
            val core by animateFloatAsState(
                if (pressed || taking) 0.8f else 1f,
                spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium), label = "shutter"
            )
            Box(
                Modifier.size(80.dp).clip(CircleShape)
                    .clickable(touch, indication = null, enabled = granted && !taking, role = Role.Button) { take() }
                    .semantics { contentDescription = "찍기" },
                contentAlignment = Alignment.Center
            ) {
                Box(Modifier.fillMaxSize().border(3.5.dp, Color.White, CircleShape))
                Box(
                    Modifier.size(62.dp).graphicsLayer { scaleX = core; scaleY = core }.clip(CircleShape)
                        .background(if (granted) Color.White else Color.White.copy(alpha = 0.35f))
                )
                if (taking) CircularProgressIndicator(
                    Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.primaryContainer, strokeWidth = 3.5.dp
                )
            }
            Box(Modifier.width(72.dp), contentAlignment = Alignment.Center) {
                if (hasTorch) IconButton(onClick = { torch = !torch; controller.enableTorch(torch) }) {
                    Icon(
                        if (torch) Icons.Default.FlashOn else Icons.Default.FlashOff,
                        if (torch) "조명 끄기" else "조명 켜기",
                        tint = Color.White
                    )
                }
            }
        }
    }
}
