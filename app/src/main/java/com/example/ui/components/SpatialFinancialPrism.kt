package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.example.ui.spatial.SpatialMath
import com.example.ui.theme.IngIndigo
import com.example.ui.theme.IngIndigoElevated
import com.example.ui.theme.IngOrange
import com.example.ui.theme.IngSlateIndigo
import com.example.ui.theme.IngTeal
import com.example.ui.theme.StatusPaid
import com.example.ui.theme.StatusPending

/**
 * Data payload projected onto the 6 faces of the interactive 3D financial prism.
 */
data class SpatialCubeFaceMetric(
    val title: String,
    val value: String,
    val sublabel: String,
    val baseColor: Color
)

/**
 * GPU-lightweight Compose Canvas 3D Financial Prism with perspective projection,
 * painter's-algorithm face sorting, directional lighting, edge glow, and touch orbit.
 */
@Composable
fun SpatialFinancialPrism(
    faces: List<SpatialCubeFaceMetric>,
    pitchDegrees: Float,
    yawDegrees: Float,
    onOrbitDrag: (deltaPitch: Float, deltaYaw: Float) -> Unit,
    modifier: Modifier = Modifier,
    rollDegrees: Float = 0f,
    isDarkSurface: Boolean = true
) {
    val density = LocalDensity.current
    val titleSizePx = with(density) { 10.dp.toPx() }
    val valueSizePx = with(density) { 15.dp.toPx() }
    val subSizePx = with(density) { 9.dp.toPx() }

    val defaultPalette = listOf(
        IngIndigoElevated,
        IngSlateIndigo,
        IngOrange,
        IngTeal,
        StatusPaid,
        StatusPending
    )

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onOrbitDrag(dragAmount.y * 0.45f, dragAmount.x * 0.45f)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.52f
            val cubeScale = minOf(size.width, size.height) * 0.25f

            // Ambient floor shadow beneath the floating 3D prism
            val shadowCenter = Offset(cx, cy + cubeScale * 1.48f)
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        (if (isDarkSurface) Color.Black else IngIndigo).copy(alpha = 0.28f),
                        Color.Transparent
                    ),
                    center = shadowCenter,
                    radius = cubeScale * 1.35f
                ),
                topLeft = Offset(shadowCenter.x - cubeScale * 1.25f, shadowCenter.y - cubeScale * 0.32f),
                size = androidx.compose.ui.geometry.Size(cubeScale * 2.5f, cubeScale * 0.64f)
            )

            // Outer holographic ring halo
            drawCircle(
                color = IngOrange.copy(alpha = 0.14f),
                radius = cubeScale * 1.62f,
                center = Offset(cx, cy),
                style = Stroke(width = 1.5f)
            )
            drawCircle(
                color = IngTeal.copy(alpha = 0.11f),
                radius = cubeScale * 1.85f,
                center = Offset(cx, cy),
                style = Stroke(width = 1f)
            )

            val sortedFaces = SpatialMath.buildCubeFaces(
                pitchDeg = pitchDegrees,
                yawDeg = yawDegrees,
                rollDeg = rollDegrees,
                centerX = cx,
                centerY = cy,
                scale = cubeScale,
                cameraDistance = 4.35f
            )

            val titlePaint = android.graphics.Paint().apply {
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
                textSize = titleSizePx
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            }
            val valuePaint = android.graphics.Paint().apply {
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
                textSize = valueSizePx
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            }
            val subPaint = android.graphics.Paint().apply {
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
                textSize = subSizePx
            }

            sortedFaces.forEach { face ->
                val metric = faces.getOrNull(face.faceIndex)
                val baseColor = metric?.baseColor ?: defaultPalette[face.faceIndex % defaultPalette.size]
                val lit = 0.55f + face.lightIntensity * 0.55f
                val faceColor = Color(
                    red = (baseColor.red * lit).coerceIn(0f, 1f),
                    green = (baseColor.green * lit).coerceIn(0f, 1f),
                    blue = (baseColor.blue * lit).coerceIn(0f, 1f),
                    alpha = if (face.normalZ >= 0f) 0.94f else 0.36f
                )

                val path = Path().apply {
                    moveTo(face.corners[0].x, face.corners[0].y)
                    for (i in 1 until face.corners.size) {
                        lineTo(face.corners[i].x, face.corners[i].y)
                    }
                    close()
                }

                // Draw solid face with subtle top-left glass gradient
                drawPath(
                    path = path,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            faceColor.copy(alpha = faceColor.alpha),
                            Color(
                                red = (faceColor.red * 0.72f).coerceIn(0f, 1f),
                                green = (faceColor.green * 0.72f).coerceIn(0f, 1f),
                                blue = (faceColor.blue * 0.80f).coerceIn(0f, 1f),
                                alpha = faceColor.alpha
                            )
                        ),
                        start = Offset(face.corners[0].x, face.corners[0].y),
                        end = Offset(face.corners[2].x, face.corners[2].y)
                    )
                )

                // Edge glow highlight
                drawPath(
                    path = path,
                    color = Color.White.copy(alpha = if (face.normalZ >= 0f) 0.45f else 0.14f),
                    style = Stroke(width = if (face.normalZ >= 0f) 2.2f else 1f, join = StrokeJoin.Round)
                )

                // Render metric text on visible forward-facing facets
                if (metric != null && face.normalZ > 0.20f) {
                    val textAlpha = ((face.normalZ - 0.20f) / 0.55f).coerceIn(0f, 1f)
                    val androidColor = android.graphics.Color.argb(
                        (textAlpha * 255).toInt(), 255, 255, 255
                    )
                    val mutedColor = android.graphics.Color.argb(
                        (textAlpha * 210).toInt(), 230, 236, 250
                    )

                    titlePaint.color = mutedColor
                    valuePaint.color = androidColor
                    subPaint.color = mutedColor

                    val nc = drawContext.canvas.nativeCanvas
                    val x = face.center.x
                    val y = face.center.y
                    nc.drawText(metric.title.uppercase(), x, y - valueSizePx * 0.85f, titlePaint)
                    nc.drawText(metric.value, x, y + valueSizePx * 0.28f, valuePaint)
                    nc.drawText(metric.sublabel, x, y + valueSizePx * 1.15f, subPaint)
                }
            }
        }
    }
}
