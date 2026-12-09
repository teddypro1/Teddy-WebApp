package com.teddy.bpositive.ui.dialogs

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

@Composable
fun ProfileImageCropDialog(
    imageUri: Uri,
    isCover: Boolean,
    onDismiss: () -> Unit,
    onCropped: (Uri) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var bitmap by remember(imageUri) { mutableStateOf<Bitmap?>(null) }
    var loadError by remember(imageUri) { mutableStateOf("") }
    var zoom by remember(imageUri) { mutableFloatStateOf(1f) }
    var rotation by remember(imageUri) { mutableIntStateOf(0) }
    var panX by remember(imageUri) { mutableFloatStateOf(0f) }
    var panY by remember(imageUri) { mutableFloatStateOf(0f) }
    var viewportSize by remember(imageUri) { mutableStateOf(IntSize.Zero) }
    var isProcessing by remember { mutableStateOf(false) }

    LaunchedEffect(imageUri) {
        val loaded = withContext(Dispatchers.IO) { decodeSampledBitmap(context, imageUri) }
        bitmap = loaded
        if (loaded == null) loadError = "Could not open this image. Please choose another photo."
    }

    Dialog(onDismissRequest = { if (!isProcessing) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(if (isCover) "Adjust cover photo" else "Crop profile picture",
                    style = MaterialTheme.typography.titleLarge)
                Text(
                    if (isCover) "Drag to position, zoom, and rotate your 16:9 cover."
                    else "Drag to position, zoom, and rotate your square profile photo.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )

                val image = bitmap
                if (image == null && loadError.isBlank()) {
                    Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (image == null) {
                    Text(loadError, color = MaterialTheme.colorScheme.error)
                } else {
                    BoxWithConstraints(
                        modifier = Modifier.fillMaxWidth()
                            .aspectRatio(if (isCover) 16f / 9f else 1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF18231D))
                            .onSizeChanged { viewportSize = it }
                            .pointerInput(imageUri, rotation, zoom, viewportSize) {
                                detectDragGestures { change, drag ->
                                    val viewportWidth = viewportSize.width.toFloat()
                                    val viewportHeight = viewportSize.height.toFloat()
                                    if (viewportWidth > 0f && viewportHeight > 0f) {
                                        val rotatedWidth = if (rotation % 180 == 0) image.width else image.height
                                        val rotatedHeight = if (rotation % 180 == 0) image.height else image.width
                                        val baseScale = max(viewportWidth / rotatedWidth, viewportHeight / rotatedHeight)
                                        val maxPanX = max(0f, (rotatedWidth * baseScale * zoom - viewportWidth) / 2f)
                                        val maxPanY = max(0f, (rotatedHeight * baseScale * zoom - viewportHeight) / 2f)
                                        panX = (panX + drag.x).coerceIn(-maxPanX, maxPanX)
                                        panY = (panY + drag.y).coerceIn(-maxPanY, maxPanY)
                                    }
                                    change.consume()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val viewportWidth = with(density) { maxWidth.toPx() }
                        val viewportHeight = with(density) { maxHeight.toPx() }
                        val rotatedWidth = if (rotation % 180 == 0) image.width else image.height
                        val rotatedHeight = if (rotation % 180 == 0) image.height else image.width
                        val baseScale = max(viewportWidth / rotatedWidth, viewportHeight / rotatedHeight)
                        Image(
                            bitmap = image.asImageBitmap(),
                            contentDescription = "Image crop preview",
                            modifier = Modifier
                                .size(
                                    width = with(density) { (image.width * baseScale).toDp() },
                                    height = with(density) { (image.height * baseScale).toDp() }
                                )
                                .graphicsLayer {
                                    rotationZ = rotation.toFloat()
                                    scaleX = zoom
                                    scaleY = zoom
                                    translationX = panX
                                    translationY = panY
                                },
                            contentScale = ContentScale.FillBounds
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Zoom", style = MaterialTheme.typography.labelLarge)
                        Slider(
                            value = zoom,
                            onValueChange = { zoom = it },
                            valueRange = 1f..3f,
                            modifier = Modifier.weight(1f)
                        )
                        Text("${(zoom * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { rotation = (rotation + 90) % 360 },
                            enabled = !isProcessing, modifier = Modifier.weight(1f)) {
                            Text("Rotate 90°")
                        }
                        TextButton(onClick = {
                            zoom = 1f
                            rotation = 0
                            panX = 0f
                            panY = 0f
                        }, enabled = !isProcessing) { Text("Reset") }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isProcessing,
                        modifier = Modifier.weight(1f)
                    ) { Text("Cancel") }
                    Button(
                        onClick = {
                            val source = bitmap ?: return@Button
                            if (viewportSize.width <= 0 || viewportSize.height <= 0) return@Button
                            isProcessing = true
                            val widthPx = viewportSize.width.toFloat()
                            val heightPx = viewportSize.height.toFloat()
                            val rotatedW = if (rotation % 180 == 0) source.width else source.height
                            val rotatedH = if (rotation % 180 == 0) source.height else source.width
                            val baseScale = max(widthPx / rotatedW, heightPx / rotatedH)
                            scope.launch {
                                val file = withContext(Dispatchers.IO) {
                                    renderCropToCache(
                                        context, source, isCover, baseScale, zoom, rotation,
                                        panX, panY, widthPx, heightPx
                                    )
                                }
                                isProcessing = false
                                if (file != null) onCropped(Uri.fromFile(file))
                                else loadError = "Could not prepare the cropped photo. Please try again."
                            }
                        },
                        enabled = bitmap != null && !isProcessing && loadError.isBlank() &&
                            viewportSize.width > 0 && viewportSize.height > 0,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isProcessing) CircularProgressIndicator(
                            modifier = Modifier.size(17.dp), strokeWidth = 2.dp
                        ) else Text("Use photo")
                    }
                }
            }
        }
    }
}

private fun decodeSampledBitmap(context: Context, uri: Uri): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (max(bounds.outWidth / sample, bounds.outHeight / sample) > 2048) sample *= 2
    val options = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    return context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, options)
    }
}

private fun renderCropToCache(
    context: Context,
    source: Bitmap,
    isCover: Boolean,
    baseScale: Float,
    zoom: Float,
    rotation: Int,
    panX: Float,
    panY: Float,
    viewportWidth: Float,
    viewportHeight: Float
): File? {
    return try {
        val outWidth = if (isCover) 1280 else 512
        val outHeight = if (isCover) 720 else 512
        val outputScaleX = outWidth / viewportWidth
        val outputScaleY = outHeight / viewportHeight
        val scale = baseScale * zoom * outputScaleX
        val angle = Math.toRadians(rotation.toDouble())
        val a = (scale * cos(angle)).toFloat()
        val b = (-scale * sin(angle)).toFloat()
        val d = (scale * sin(angle)).toFloat()
        val e = (scale * cos(angle)).toFloat()
        val centerX = outWidth / 2f
        val centerY = outHeight / 2f
        val sourceCenterX = source.width / 2f
        val sourceCenterY = source.height / 2f
        val translatedX = panX * outputScaleX
        val translatedY = panY * outputScaleY
        val matrix = Matrix().apply {
            setValues(floatArrayOf(
                a, b, centerX + translatedX - a * sourceCenterX - b * sourceCenterY,
                d, e, centerY + translatedY - d * sourceCenterX - e * sourceCenterY,
                0f, 0f, 1f
            ))
        }
        val output = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        AndroidCanvas(output).drawBitmap(source, matrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        val file = File(context.cacheDir, "profile_crop_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { output.compress(Bitmap.CompressFormat.JPEG, 91, it) }
        output.recycle()
        file
    } catch (_: Exception) {
        null
    }
}
