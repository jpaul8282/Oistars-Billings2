package com.example.ui.spatial

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.IngIndigo
import com.example.ui.theme.IngOrange
import com.example.ui.theme.IngTeal

enum class SpatialSensorSource {
    ROTATION_VECTOR,
    GRAVITY,
    ACCELEROMETER,
    TOUCH_ONLY
}

@Immutable
data class SpatialState(
    val enabled: Boolean = true,
    val intensity: Float = 0.7f,
    val ambientGridEnabled: Boolean = true,
    val pitchDegrees: Float = 0f,
    val rollDegrees: Float = 0f,
    val sensorSource: SpatialSensorSource = SpatialSensorSource.TOUCH_ONLY,
    val onCalibrate: () -> Unit = {}
) {
    val effectivePitch: Float
        get() = if (enabled) pitchDegrees * intensity else 0f

    val effectiveRoll: Float
        get() = if (enabled) rollDegrees * intensity else 0f
}

val LocalSpatialState = compositionLocalOf { SpatialState() }

/**
 * Provides real hardware-sensor-driven 3D-Spatial orientation state down the Compose tree.
 * Automatically pauses/resumes sensor listeners with the host lifecycle and remaps axes
 * exclusively via [DisplayManager].
 */
@Composable
fun ProvideSpatialState(
    enabled: Boolean,
    intensity: Float,
    ambientGridEnabled: Boolean,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var rawPitchDeg by remember { mutableFloatStateOf(0f) }
    var rawRollDeg by remember { mutableFloatStateOf(0f) }
    var baselinePitchDeg by remember { mutableFloatStateOf(0f) }
    var baselineRollDeg by remember { mutableFloatStateOf(0f) }
    var hasBaseline by remember { mutableStateOf(false) }

    var smoothedPitch by remember { mutableFloatStateOf(0f) }
    var smoothedRoll by remember { mutableFloatStateOf(0f) }
    var sensorSource by remember { mutableStateOf(SpatialSensorSource.TOUCH_ONLY) }

    val calibrate: () -> Unit = remember {
        {
            baselinePitchDeg = rawPitchDeg
            baselineRollDeg = rawRollDeg
            hasBaseline = true
            smoothedPitch = 0f
            smoothedRoll = 0f
        }
    }

    DisposableEffect(context, lifecycleOwner, enabled) {
        if (!enabled) {
            smoothedPitch = 0f
            smoothedRoll = 0f
            sensorSource = SpatialSensorSource.TOUCH_ONLY
            return@DisposableEffect onDispose {}
        }

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val displayManager = context.getSystemService(DisplayManager::class.java)

        val rotationVector = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val gravitySensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
        val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        val activeSensor = rotationVector ?: gravitySensor ?: accelerometer
        sensorSource = when (activeSensor?.type) {
            Sensor.TYPE_ROTATION_VECTOR -> SpatialSensorSource.ROTATION_VECTOR
            Sensor.TYPE_GRAVITY -> SpatialSensorSource.GRAVITY
            Sensor.TYPE_ACCELEROMETER -> SpatialSensorSource.ACCELEROMETER
            else -> SpatialSensorSource.TOUCH_ONLY
        }

        if (sensorManager == null || activeSensor == null) {
            return@DisposableEffect onDispose {}
        }

        val rotationMatrix = FloatArray(9)
        val remappedMatrix = FloatArray(9)
        val orientation = FloatArray(3)

        fun currentDisplayRotation(): Int {
            return displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
        }

        fun updateFromPitchRoll(nextPitchDeg: Float, nextRollDeg: Float) {
            rawPitchDeg = nextPitchDeg
            rawRollDeg = nextRollDeg
            if (!hasBaseline) {
                baselinePitchDeg = nextPitchDeg
                baselineRollDeg = nextRollDeg
                hasBaseline = true
            }
            val targetPitch = SpatialMath.calibrateTiltDegrees(nextPitchDeg, baselinePitchDeg)
            val targetRoll = SpatialMath.calibrateTiltDegrees(nextRollDeg, baselineRollDeg)
            smoothedPitch = SpatialMath.smoothValue(smoothedPitch, targetPitch, alpha = 0.14f)
            smoothedRoll = SpatialMath.smoothValue(smoothedRoll, targetRoll, alpha = 0.14f)
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                        val (axisX, axisY) = when (currentDisplayRotation()) {
                            Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                            Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                            Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                            else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                        }
                        SensorManager.remapCoordinateSystem(rotationMatrix, axisX, axisY, remappedMatrix)
                        SensorManager.getOrientation(remappedMatrix, orientation)
                        val pitchDeg = Math.toDegrees(orientation[1].toDouble()).toFloat()
                        val rollDeg = Math.toDegrees(orientation[2].toDouble()).toFloat()
                        updateFromPitchRoll(pitchDeg, rollDeg)
                    }

                    Sensor.TYPE_GRAVITY, Sensor.TYPE_ACCELEROMETER -> {
                        val (gx, gy) = when (currentDisplayRotation()) {
                            Surface.ROTATION_90 -> -event.values[1] to event.values[0]
                            Surface.ROTATION_180 -> -event.values[0] to -event.values[1]
                            Surface.ROTATION_270 -> event.values[1] to -event.values[0]
                            else -> event.values[0] to event.values[1]
                        }
                        val gz = event.values[2]
                        val pitchDeg = Math.toDegrees(
                            kotlin.math.atan2(gy.toDouble(), gz.toDouble())
                        ).toFloat()
                        val rollDeg = Math.toDegrees(
                            kotlin.math.atan2(-gx.toDouble(), kotlin.math.sqrt((gy * gy + gz * gz).toDouble()))
                        ).toFloat()
                        updateFromPitchRoll(pitchDeg, rollDeg)
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        fun register() {
            sensorManager.registerListener(listener, activeSensor, SensorManager.SENSOR_DELAY_GAME)
        }

        fun unregister() {
            sensorManager.unregisterListener(listener)
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> register()
                Lifecycle.Event.ON_PAUSE -> unregister()
                else -> Unit
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            register()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregister()
        }
    }

    val spatialState = remember(enabled, intensity, ambientGridEnabled, smoothedPitch, smoothedRoll, sensorSource, calibrate) {
        SpatialState(
            enabled = enabled,
            intensity = intensity.coerceIn(0f, 1f),
            ambientGridEnabled = ambientGridEnabled,
            pitchDegrees = smoothedPitch,
            rollDegrees = smoothedRoll,
            sensorSource = sensorSource,
            onCalibrate = calibrate
        )
    }

    CompositionLocalProvider(LocalSpatialState provides spatialState) {
        content()
    }
}

/**
 * Applies GPU-accelerated 3D perspective tilt, depth elevation, parallax offset,
 * and an optional specular light sheen driven by [LocalSpatialState].
 */
@Composable
fun Modifier.spatialTilt3D(
    maxTiltDegrees: Float = 7.5f,
    parallaxDp: Dp = 6.dp,
    elevationDp: Dp = 10.dp,
    specularHighlight: Boolean = true,
    extraPitchDegrees: Float = 0f,
    extraYawDegrees: Float = 0f
): Modifier {
    val spatial = LocalSpatialState.current
    val density = LocalDensity.current

    val targetRotX = if (spatial.enabled) {
        SpatialMath.clampAngle(spatial.effectivePitch * (maxTiltDegrees / 18f) + extraPitchDegrees, maxTiltDegrees + 12f)
    } else 0f
    val targetRotY = if (spatial.enabled) {
        SpatialMath.clampAngle(-spatial.effectiveRoll * (maxTiltDegrees / 18f) + extraYawDegrees, maxTiltDegrees + 12f)
    } else 0f

    val rotX by animateFloatAsState(
        targetValue = targetRotX,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.78f),
        label = "spatialRotX"
    )
    val rotY by animateFloatAsState(
        targetValue = targetRotY,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.78f),
        label = "spatialRotY"
    )

    val shiftPx = with(density) { parallaxDp.toPx() }
    val elevPx = with(density) { elevationDp.toPx() }
    val camDist = 14f * density.density

    return this
        .graphicsLayer {
            rotationX = rotX
            rotationY = rotY
            cameraDistance = camDist
            translationX = if (spatial.enabled) (-rotY / maxTiltDegrees.coerceAtLeast(1f)) * shiftPx else 0f
            translationY = if (spatial.enabled) (rotX / maxTiltDegrees.coerceAtLeast(1f)) * shiftPx else 0f
            shadowElevation = if (spatial.enabled) elevPx * (0.65f + 0.35f * spatial.intensity) else 0f
        }
        .then(
            if (specularHighlight && spatial.enabled) {
                Modifier.drawWithContent {
                    drawContent()
                    val cx = size.width * (0.5f - (rotY / 28f)).coerceIn(0.05f, 0.95f)
                    val cy = size.height * (0.35f + (rotX / 28f)).coerceIn(0.05f, 0.95f)
                    val sheenRadius = size.maxDimension * 0.72f
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.09f * spatial.intensity),
                                Color.Transparent
                            ),
                            center = Offset(cx, cy),
                            radius = sheenRadius
                        )
                    )
                }
            } else {
                Modifier
            }
        )
}

/**
 * Adds a subtle inner Z-layer parallax shift so foreground amounts, badges,
 * and icons appear to float above the host 3D card plane.
 */
@Composable
fun Modifier.spatialDepthLayer(depthDp: Dp = 4.dp): Modifier {
    val spatial = LocalSpatialState.current
    if (!spatial.enabled) return this
    val density = LocalDensity.current
    val maxPx = with(density) { depthDp.toPx() }
    val tx = (spatial.effectiveRoll / 22f).coerceIn(-1f, 1f) * maxPx
    val ty = (spatial.effectivePitch / 22f).coerceIn(-1f, 1f) * maxPx
    return this.graphicsLayer {
        translationX = tx
        translationY = ty
    }
}

/**
 * Architectural 3D perspective floor grid and ambient depth glow rendered behind screens
 * when [SpatialState.ambientGridEnabled] is active.
 */
@Composable
fun SpatialBackdropMesh(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val spatial = LocalSpatialState.current
    val baseGridColor = MaterialTheme.colorScheme.outline

    Box(modifier = modifier.fillMaxSize()) {
        if (spatial.enabled && spatial.ambientGridEnabled) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val tiltX = (spatial.effectiveRoll / 24f).coerceIn(-1f, 1f)
                val tiltY = (spatial.effectivePitch / 24f).coerceIn(-1f, 1f)

                // Soft atmospheric light orbs responding to device tilt
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            IngOrange.copy(alpha = 0.065f * spatial.intensity),
                            Color.Transparent
                        ),
                        center = Offset(w * (0.82f - tiltX * 0.14f), h * (0.10f + tiltY * 0.08f)),
                        radius = w * 0.58f
                    ),
                    radius = w * 0.58f,
                    center = Offset(w * (0.82f - tiltX * 0.14f), h * (0.10f + tiltY * 0.08f))
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            IngTeal.copy(alpha = 0.055f * spatial.intensity),
                            Color.Transparent
                        ),
                        center = Offset(w * (0.18f + tiltX * 0.12f), h * (0.58f - tiltY * 0.10f)),
                        radius = w * 0.52f
                    ),
                    radius = w * 0.52f,
                    center = Offset(w * (0.18f + tiltX * 0.12f), h * (0.58f - tiltY * 0.10f))
                )

                // Perspective horizon lines toward a subtle vanishing point
                val horizonY = h * (0.34f + tiltY * 0.05f)
                val vanishX = w * (0.5f - tiltX * 0.10f)
                val gridAlpha = 0.16f * spatial.intensity
                val rayCount = 8
                for (i in -rayCount..rayCount) {
                    val bottomX = w * 0.5f + i * (w * 0.18f)
                    drawLine(
                        color = baseGridColor.copy(alpha = gridAlpha * (1f - kotlin.math.abs(i) / (rayCount + 2f))),
                        start = Offset(vanishX, horizonY),
                        end = Offset(bottomX, h),
                        strokeWidth = 1f
                    )
                }

                // Depth-spaced horizontal rings
                val rowFractions = listOf(0.06f, 0.14f, 0.25f, 0.40f, 0.58f, 0.80f, 1.0f)
                rowFractions.forEach { f ->
                    val y = horizonY + (h - horizonY) * f
                    drawLine(
                        color = baseGridColor.copy(alpha = gridAlpha * (0.4f + 0.6f * f)),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1f
                    )
                }

                // Subtle indigo top sheen accent
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            IngIndigo.copy(alpha = 0.03f * spatial.intensity),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = horizonY
                    )
                )
            }
        }
        content()
    }
}
