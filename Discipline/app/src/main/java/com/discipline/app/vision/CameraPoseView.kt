package com.discipline.app.vision

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

private val PoseLime = Color(0xFFC7F36B)
private val CameraPanel = Color(0xFF181C21)

@Composable
fun CameraPoseView(
    exercise: String,
    isActive: Boolean = true,
    onFeedback: (ExerciseFeedback) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> hasPermission = granted }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (hasPermission) {
            LivePoseCamera(exercise, isActive, onFeedback, Modifier.fillMaxSize())
        } else {
            Column(
                Modifier.fillMaxWidth().height(330.dp).background(CameraPanel, RoundedCornerShape(20.dp)).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Default.CameraAlt, contentDescription = null, tint = PoseLime, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(12.dp))
                Text("Нужен доступ к камере", fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.height(6.dp))
                Text("Камера нужна, чтобы распознавать положение тела. Видео обрабатывается на устройстве.", color = Color.LightGray, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                    Text("Разрешить камеру")
                }
            }
        }
    }
}

@Composable
private fun LivePoseCamera(
    exercise: String,
    isActive: Boolean,
    onFeedback: (ExerciseFeedback) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var landmarks by remember { mutableStateOf<List<PosePoint>>(emptyList()) }
    var poseImageSize by remember { mutableStateOf(0 to 0) }
    val exerciseAnalyzer = remember(exercise) { ExerciseAnalyzer() }
    val currentAnalyzer by rememberUpdatedState(exerciseAnalyzer)
    val currentExercise by rememberUpdatedState(exercise)
    val currentIsActive by rememberUpdatedState(isActive)
    val currentOnFeedback by rememberUpdatedState(onFeedback)
    var detectorError by remember { mutableStateOf<String?>(null) }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }

    val poseHelper = remember(context) {
        PoseLandmarkerHelper(
            context = context,
            onLandmarks = { points, imageWidth, imageHeight ->
                landmarks = points
                if (imageWidth > 0 && imageHeight > 0) poseImageSize = imageWidth to imageHeight
                if (currentIsActive) currentOnFeedback(currentAnalyzer.process(currentExercise, points))
            },
            onError = { detectorError = it }
        )
    }
    LaunchedEffect(exercise) { poseHelper.setExercise(exercise) }
    DisposableEffect(poseHelper, cameraExecutor) {
        onDispose {
            cameraProvider?.unbindAll()
            cameraExecutor.shutdown()
            poseHelper.close()
        }
    }

    Box(modifier = modifier.background(Color.Black, RoundedCornerShape(20.dp))) {
        CameraPreviewWithAnalysis(
            context = context,
            lifecycleOwner = lifecycleOwner,
            poseHelper = poseHelper,
            analysisExecutor = cameraExecutor,
            lensFacing = lensFacing,
            onProviderReady = { cameraProvider = it },
            onError = { detectorError = it },
            modifier = Modifier.fillMaxSize()
        )
        PoseOverlay(
            landmarks = landmarks,
            mirrorHorizontally = lensFacing == CameraSelector.LENS_FACING_FRONT,
            imageWidth = poseImageSize.first,
            imageHeight = poseImageSize.second,
            pushUpMode = exercise.contains("отжим", ignoreCase = true),
            modifier = Modifier.fillMaxSize()
        )

        FilledIconButton(
            onClick = {
                landmarks = emptyList()
                poseImageSize = 0 to 0
                exerciseAnalyzer.resetTracking()
                lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK)
                    CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
            },
            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xCC101418), contentColor = PoseLime)
        ) {
            Icon(Icons.Default.Cameraswitch, contentDescription = "Переключить камеру")
        }

        Surface(
            color = Color(0xCC101418),
            shape = RoundedCornerShape(50),
            modifier = Modifier.align(Alignment.TopStart).padding(12.dp)
        ) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (landmarks.isNotEmpty()) Icons.Default.CheckCircle else Icons.Default.PersonSearch,
                    contentDescription = null,
                    tint = if (landmarks.isNotEmpty()) PoseLime else Color.White
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (landmarks.isNotEmpty()) "Скелет обнаружен · ${landmarks.size}/33" else "Ищем положение тела…",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }

        if (detectorError != null) {
            Surface(
                color = Color(0xDD6B2424),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp)
            ) {
                Text(detectorError.orEmpty(), color = Color.White, modifier = Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun CameraPreviewWithAnalysis(
    context: Context,
    lifecycleOwner: LifecycleOwner,
    poseHelper: PoseLandmarkerHelper,
    analysisExecutor: ExecutorService,
    lensFacing: Int,
    onProviderReady: (ProcessCameraProvider) -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    key(lensFacing) {
        AndroidView(
        modifier = modifier,
        factory = { viewContext ->
            val previewView = PreviewView(viewContext).apply {
                scaleType = PreviewView.ScaleType.FIT_CENTER
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            }
            val cameraProviderFuture = ProcessCameraProvider.getInstance(viewContext)
            cameraProviderFuture.addListener({
                try {
                    val cameraProvider = cameraProviderFuture.get()
                    onProviderReady(cameraProvider)
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setTargetResolution(android.util.Size(640, 480))
                        .build()

                    analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                        try {
                            val source = imageProxy.toBitmap()
                            val upright = rotateBitmap(source, imageProxy.imageInfo.rotationDegrees)
                            poseHelper.detect(upright)
                            if (upright !== source) source.recycle()
                        } catch (exception: Exception) {
                            onError(exception.message ?: "Ошибка обработки изображения камеры")
                        } finally {
                            imageProxy.close()
                        }
                    }

                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.Builder().requireLensFacing(lensFacing).build(),
                        preview,
                        analysis
                    )
                } catch (exception: Exception) {
                    onError(exception.message ?: "Не удалось запустить камеру")
                }
            }, ContextCompat.getMainExecutor(viewContext))
            previewView
        }
        )
    }
}

private fun rotateBitmap(bitmap: Bitmap, rotationDegrees: Int): Bitmap {
    if (rotationDegrees == 0) return bitmap
    val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}

@Composable
private fun PoseOverlay(
    landmarks: List<PosePoint>,
    mirrorHorizontally: Boolean,
    imageWidth: Int,
    imageHeight: Int,
    pushUpMode: Boolean,
    modifier: Modifier = Modifier
) {
    val connections = remember {
        listOf(
            0 to 1, 1 to 2, 2 to 3, 3 to 7, 0 to 4, 4 to 5, 5 to 6, 6 to 8,
            9 to 10, 11 to 12,
            11 to 13, 13 to 15, 15 to 17, 15 to 19, 15 to 21, 17 to 19,
            12 to 14, 14 to 16, 16 to 18, 16 to 20, 16 to 22, 18 to 20,
            11 to 23, 12 to 24, 23 to 24,
            23 to 25, 25 to 27, 27 to 29, 29 to 31, 27 to 31,
            24 to 26, 26 to 28, 28 to 30, 30 to 32, 28 to 32
        )
    }

    Canvas(modifier = modifier) {
        if (landmarks.size < 33) return@Canvas
        // PreviewView uses FIT_CENTER. Apply the same aspect-fit transform to the
        // normalized MediaPipe coordinates; otherwise the skeleton stretches to the
        // entire Compose box and appears shifted relative to the camera image.
        val sourceWidth = imageWidth.takeIf { it > 0 }?.toFloat() ?: size.width
        val sourceHeight = imageHeight.takeIf { it > 0 }?.toFloat() ?: size.height
        val scale = minOf(size.width / sourceWidth, size.height / sourceHeight)
        val renderedWidth = sourceWidth * scale
        val renderedHeight = sourceHeight * scale
        val offsetX = (size.width - renderedWidth) / 2f
        val offsetY = (size.height - renderedHeight) / 2f
        fun point(index: Int): Offset {
            val normalizedX = (if (mirrorHorizontally) 1f - landmarks[index].x else landmarks[index].x)
                .coerceIn(0f, 1f)
            val normalizedY = landmarks[index].y.coerceIn(0f, 1f)
            return Offset(offsetX + normalizedX * renderedWidth, offsetY + normalizedY * renderedHeight)
        }
        val pushUpLandmarks = setOf(11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24)
        val visibleConnections = if (pushUpMode) {
            connections.filter { (start, end) ->
                start in pushUpLandmarks && end in pushUpLandmarks &&
                    landmarks[start].visibility >= 0.30f && landmarks[end].visibility >= 0.30f &&
                    landmarks[start].presence >= 0.25f && landmarks[end].presence >= 0.25f
            }
        } else connections
        visibleConnections.forEach { (start, end) ->
            drawLine(
                color = PoseLime,
                start = point(start),
                end = point(end),
                strokeWidth = 4.dp.toPx()
            )
        }
        landmarks.forEachIndexed { index, _ ->
            if ((!pushUpMode || index in pushUpLandmarks) &&
                (!pushUpMode || (landmarks[index].visibility >= 0.30f && landmarks[index].presence >= 0.25f))) {
                val radius = if (index in listOf(11, 12, 23, 24)) 5.dp.toPx() else 3.5.dp.toPx()
                drawCircle(color = Color.White, radius = radius + 1.5.dp.toPx(), center = point(index))
                drawCircle(color = PoseLime, radius = radius, center = point(index))
            }
        }
    }
}
