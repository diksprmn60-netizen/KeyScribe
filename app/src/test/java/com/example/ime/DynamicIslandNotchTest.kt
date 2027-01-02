package com.example.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DynamicIslandNotchTest {
    @Test
    fun centersAnchorAroundDetectedCameraCutout() {
        val x = NotchPhysics.computeNotchAnchorX(
            screenWidthPx = 1080,
            cutoutCenterX = 540,
            viewWidthPx = 300,
        )
        assertEquals(390, x)

        val offsetCameraX = NotchPhysics.computeNotchAnchorX(
            screenWidthPx = 1080,
            cutoutCenterX = 200,
            viewWidthPx = 300,
        )
        assertEquals(50, offsetCameraX)
    }

    @Test
    fun clampsPullDetachmentProgressBetweenZeroAndOne() {
        assertEquals(0f, NotchPhysics.computePullDetachmentProgress(-25f))
        assertEquals(0.5f, NotchPhysics.computePullDetachmentProgress(54f, thresholdPx = 108f), 0.01f)
        assertEquals(1f, NotchPhysics.computePullDetachmentProgress(180f, thresholdPx = 108f))
    }

    @Test
    fun snapsBackWhenReleasedOrFlungIntoTopCameraZone() {
        assertTrue(
            NotchPhysics.shouldSnapBackToNotch(
                windowX = 390,
                windowY = 80,
                viewWidthPx = 300,
                screenWidthPx = 1080,
                cutoutCenterX = 540,
            )
        )
        assertFalse(
            NotchPhysics.shouldSnapBackToNotch(
                windowX = 390,
                windowY = 320,
                viewWidthPx = 300,
                screenWidthPx = 1080,
                cutoutCenterX = 540,
            )
        )
    }

    @Test
    fun resolveFlingTargetDocksOnUpwardFlingNearTopAndClampsSideFlings() {
        val dockResult = NotchPhysics.resolveFlingTarget(
            startX = 400,
            startY = 260,
            velocityX = 0f,
            velocityY = -1400f,
            viewWidthPx = 300,
            viewHeightPx = 100,
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            cutoutCenterX = 540,
        )
        assertTrue(dockResult.shouldDock)
        assertEquals(0, dockResult.targetY)
        assertEquals(390, dockResult.targetX)

        val sideFling = NotchPhysics.resolveFlingTarget(
            startX = 400,
            startY = 700,
            velocityX = 8000f,
            velocityY = 1200f,
            viewWidthPx = 300,
            viewHeightPx = 100,
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            cutoutCenterX = 540,
        )
        assertFalse(sideFling.shouldDock)
        assertEquals(1080 - 300 - NotchPhysics.SCREEN_EDGE_MARGIN_PX, sideFling.targetX)
    }
}
