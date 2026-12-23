package com.oistars.billings

import com.example.ui.spatial.SpatialMath
import com.example.ui.spatial.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpatialSystemTest {

    @Test
    fun rotateIdentityAtZeroAngles() {
        val v = Vec3(1f, -2f, 3f)
        val rotated = SpatialMath.rotate(v, pitchDeg = 0f, yawDeg = 0f, rollDeg = 0f)
        assertEquals(v.x, rotated.x, 1e-4f)
        assertEquals(v.y, rotated.y, 1e-4f)
        assertEquals(v.z, rotated.z, 1e-4f)
    }

    @Test
    fun projectAppliesPerspectiveForeshortening() {
        val near = SpatialMath.project(Vec3(1f, 0f, 1.5f), centerX = 200f, centerY = 200f, scale = 100f)
        val far = SpatialMath.project(Vec3(1f, 0f, -1.5f), centerX = 200f, centerY = 200f, scale = 100f)
        assertTrue("Closer vertex must project further from center than far vertex", near.x > far.x)
    }

    @Test
    fun buildCubeFacesReturnsSixFacesSortedBackToFront() {
        val faces = SpatialMath.buildCubeFaces(
            pitchDeg = -22f,
            yawDeg = 35f,
            rollDeg = 4f,
            centerX = 180f,
            centerY = 180f,
            scale = 80f
        )
        assertEquals(6, faces.size)
        for (i in 0 until faces.lastIndex) {
            assertTrue(
                "Faces must be ordered back-to-front by averageZ",
                faces[i].averageZ <= faces[i + 1].averageZ + 1e-4f
            )
        }
        assertTrue("Every face must have 4 projected corners", faces.all { it.corners.size == 4 })
        assertTrue("Light intensity must be normalized", faces.all { it.lightIntensity in 0.18f..1f })
    }

    @Test
    fun calibrateTiltAppliesDeadZoneAndClamping() {
        assertEquals(0f, SpatialMath.calibrateTiltDegrees(10.3f, baselineDegrees = 10f), 1e-4f)
        assertEquals(24f, SpatialMath.calibrateTiltDegrees(60f, baselineDegrees = 0f), 1e-4f)
        assertEquals(-24f, SpatialMath.calibrateTiltDegrees(-60f, baselineDegrees = 0f), 1e-4f)
        assertEquals(0f, SpatialMath.clampAngle(Float.NaN), 1e-4f)
    }

    @Test
    fun computeLayerOffsetIsSymmetricAroundCenter() {
        val offsets = (0 until 4).map { SpatialMath.computeLayerOffsetY(it, totalLayers = 4, spreadFactor = 10f) }
        assertEquals(-offsets[3], offsets[0], 1e-4f)
        assertEquals(-offsets[2], offsets[1], 1e-4f)
        assertTrue(offsets[0] < offsets[1] && offsets[1] < offsets[2] && offsets[2] < offsets[3])
    }
}
