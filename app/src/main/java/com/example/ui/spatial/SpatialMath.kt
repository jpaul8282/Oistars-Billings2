package com.example.ui.spatial

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Immutable 3D point/vector used by the Oistars 3D-Spatial engine.
 */
data class Vec3(val x: Float, val y: Float, val z: Float)

/**
 * 2D screen-space projection result preserving view-space depth [z] for sorting.
 */
data class ProjectedPoint(val x: Float, val y: Float, val z: Float)

/**
 * One face of a 3D prism/cube after rotation and projection.
 */
data class SpatialFaceRender(
    val faceIndex: Int,
    val corners: List<ProjectedPoint>,
    val center: ProjectedPoint,
    val normalZ: Float,
    val averageZ: Float,
    val lightIntensity: Float
)

/**
 * Pure Kotlin 3D math kernel for perspective projection, rotation, calibration,
 * and painter's-algorithm depth sorting. Zero Android dependencies for fast JVM testing.
 */
object SpatialMath {

    fun clampAngle(degrees: Float, maxDegrees: Float = 24f): Float {
        if (!degrees.isFinite()) return 0f
        return degrees.coerceIn(-maxDegrees, maxDegrees)
    }

    fun smoothValue(current: Float, target: Float, alpha: Float = 0.16f): Float {
        if (!target.isFinite()) return current
        val safeAlpha = alpha.coerceIn(0.01f, 1f)
        return current + (target - current) * safeAlpha
    }

    /**
     * Rotates [v] around X (pitch) then Y (yaw) then Z (roll), angles in degrees.
     */
    fun rotate(v: Vec3, pitchDeg: Float, yawDeg: Float, rollDeg: Float = 0f): Vec3 {
        val rx = Math.toRadians(pitchDeg.toDouble())
        val ry = Math.toRadians(yawDeg.toDouble())
        val rz = Math.toRadians(rollDeg.toDouble())

        val cosX = cos(rx).toFloat()
        val sinX = sin(rx).toFloat()
        val y1 = v.y * cosX - v.z * sinX
        val z1 = v.y * sinX + v.z * cosX

        val cosY = cos(ry).toFloat()
        val sinY = sin(ry).toFloat()
        val x2 = v.x * cosY + z1 * sinY
        val z2 = -v.x * sinY + z1 * cosY

        val cosZ = cos(rz).toFloat()
        val sinZ = sin(rz).toFloat()
        val x3 = x2 * cosZ - y1 * sinZ
        val y3 = x2 * sinZ + y1 * cosZ

        return Vec3(x3, y3, z2)
    }

    /**
     * Projects a view-space [Vec3] onto 2D viewport coordinates centered at ([centerX], [centerY]).
     */
    fun project(
        v: Vec3,
        centerX: Float,
        centerY: Float,
        scale: Float,
        cameraDistance: Float = 4.2f
    ): ProjectedPoint {
        val denom = (cameraDistance - v.z).coerceAtLeast(0.6f)
        val factor = (cameraDistance / denom) * scale
        return ProjectedPoint(
            x = centerX + v.x * factor,
            y = centerY - v.y * factor,
            z = v.z
        )
    }

    /**
     * Computes all 6 faces of a unit cube (side = 2f, radius = 1f) sorted back-to-front
     * using painter's algorithm so faces render in proper 3D occlusion order.
     *
     * Face order:
     * 0 = Front (+Z), 1 = Back (-Z), 2 = Right (+X),
     * 3 = Left (-X), 4 = Top (+Y), 5 = Bottom (-Y)
     */
    fun buildCubeFaces(
        pitchDeg: Float,
        yawDeg: Float,
        rollDeg: Float = 0f,
        centerX: Float,
        centerY: Float,
        scale: Float,
        cameraDistance: Float = 4.2f
    ): List<SpatialFaceRender> {
        val vertices = arrayOf(
            Vec3(-1f, -1f, 1f),  // 0
            Vec3(1f, -1f, 1f),   // 1
            Vec3(1f, 1f, 1f),    // 2
            Vec3(-1f, 1f, 1f),   // 3
            Vec3(-1f, -1f, -1f), // 4
            Vec3(1f, -1f, -1f),  // 5
            Vec3(1f, 1f, -1f),   // 6
            Vec3(-1f, 1f, -1f)   // 7
        )

        val faceDefs = listOf(
            intArrayOf(0, 1, 2, 3), // Front (+Z)
            intArrayOf(5, 4, 7, 6), // Back (-Z)
            intArrayOf(1, 5, 6, 2), // Right (+X)
            intArrayOf(4, 0, 3, 7), // Left (-X)
            intArrayOf(3, 2, 6, 7), // Top (+Y)
            intArrayOf(4, 5, 1, 0)  // Bottom (-Y)
        )

        val faceNormals = listOf(
            Vec3(0f, 0f, 1f),
            Vec3(0f, 0f, -1f),
            Vec3(1f, 0f, 0f),
            Vec3(-1f, 0f, 0f),
            Vec3(0f, 1f, 0f),
            Vec3(0f, -1f, 0f)
        )

        // Normalized upper-front-right directional light vector
        val lightX = 0.42f
        val lightY = 0.60f
        val lightZ = 0.68f

        val rotatedVerts = vertices.map { rotate(it, pitchDeg, yawDeg, rollDeg) }

        return faceDefs.mapIndexed { index, indices ->
            val corners3D = indices.map { rotatedVerts[it] }
            val corners2D = corners3D.map { project(it, centerX, centerY, scale, cameraDistance) }
            val avgX = corners3D.map { it.x }.average().toFloat()
            val avgY = corners3D.map { it.y }.average().toFloat()
            val avgZ = corners3D.map { it.z }.average().toFloat()
            val center2D = project(Vec3(avgX, avgY, avgZ), centerX, centerY, scale, cameraDistance)
            val rotNormal = rotate(faceNormals[index], pitchDeg, yawDeg, rollDeg)
            val dot = (rotNormal.x * lightX + rotNormal.y * lightY + rotNormal.z * lightZ)
            val intensity = ((dot + 1f) * 0.5f).coerceIn(0.18f, 1f)

            SpatialFaceRender(
                faceIndex = index,
                corners = corners2D,
                center = center2D,
                normalZ = rotNormal.z,
                averageZ = avgZ,
                lightIntensity = intensity
            )
        }.sortedBy { it.averageZ }
    }

    /**
     * Converts raw pitch/roll radians delta into clamped tilt degrees with dead-zone filtering.
     */
    fun calibrateTiltDegrees(
        rawDegrees: Float,
        baselineDegrees: Float,
        deadZoneDegrees: Float = 0.6f,
        maxDegrees: Float = 24f
    ): Float {
        val delta = rawDegrees - baselineDegrees
        val filtered = if (abs(delta) < deadZoneDegrees) 0f else delta
        return clampAngle(filtered, maxDegrees)
    }

    /**
     * Computes a Z-plane offset factor for stacked holographic layer inspection.
     */
    fun computeLayerOffsetY(layerIndex: Int, totalLayers: Int, spreadFactor: Float): Float {
        if (totalLayers <= 1) return 0f
        val centered = layerIndex - (totalLayers - 1) / 2f
        return centered * spreadFactor
    }
}
