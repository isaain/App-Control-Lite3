package com.example.controllite3.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests de la tabla de estados (sección 2.2 "Lookup Table for Robot Status").
 */
class RobotStatusTest {

    private data class Row(val basic: Int, val gait: Int, val motion: Int, val expected: RobotStatus)

    @Test
    fun `resolves every entry of the 2_2 lookup table`() {
        // (basic, gait, motion) -> estado esperado
        val table = listOf(
            Row(1, 0, 0, RobotStatus.SITTING),
            Row(1, 0, 11, RobotStatus.LONG_JUMP),
            Row(4, 0, 0, RobotStatus.PREPARE),
            Row(5, 0, 0, RobotStatus.SIT_TO_STAND),
            Row(6, 0, 0, RobotStatus.TORQUE_STAND_FLAT_SLOW),
            Row(6, 0, 1, RobotStatus.STEPPING_FLAT_SLOW),
            Row(6, 0, 2, RobotStatus.TWIST),
            Row(6, 0, 4, RobotStatus.TWIST_JUMP),
            Row(6, 2, 0, RobotStatus.TORQUE_STAND_RUG_GENERAL),
            Row(6, 2, 1, RobotStatus.STEPPING_RUG_GENERAL),
            Row(6, 4, 0, RobotStatus.TORQUE_STAND_FLAT_MEDIUM),
            Row(6, 4, 1, RobotStatus.STEPPING_FLAT_MEDIUM),
            Row(6, 5, 0, RobotStatus.TORQUE_STAND_FLAT_FAST),
            Row(6, 5, 1, RobotStatus.STEPPING_FLAT_FAST),
            Row(6, 6, 0, RobotStatus.TORQUE_STAND_RUG_GRIP),
            Row(6, 6, 1, RobotStatus.STEPPING_RUG_GRIP),
            Row(6, 12, 1, RobotStatus.MOONWALK),
            Row(6, 13, 0, RobotStatus.TORQUE_STAND_RUG_HSTEP),
            Row(6, 13, 1, RobotStatus.STEPPING_RUG_HSTEP),
            Row(7, 0, 0, RobotStatus.SITTING_7),
            Row(8, 0, 0, RobotStatus.LOSE_CONTROL),
            Row(9, 0, 0, RobotStatus.POSTURE_ADJUST),
            Row(11, 0, 0, RobotStatus.FLIPPING_OVER),
            Row(16, 0, 1, RobotStatus.AI_BASE),
            Row(16, 16, 1, RobotStatus.AI_JUMP),
            Row(16, 18, 1, RobotStatus.AI_STAND),
            Row(16, 20, 1, RobotStatus.AI_FAST),
            Row(17, 0, 0, RobotStatus.RESET_TO_ZERO),
            Row(18, 0, 0, RobotStatus.BACKFLIP),
            Row(20, 0, 0, RobotStatus.HELLO),
        )

        table.forEach { row ->
            assertEquals(
                "Terna (${row.basic}, ${row.gait}, ${row.motion})",
                row.expected,
                RobotStatus.resolve(row.basic, row.gait, row.motion),
            )
        }
    }

    @Test
    fun `unknown tuple resolves to UNKNOWN`() {
        assertEquals(RobotStatus.UNKNOWN, RobotStatus.resolve(99, 99, 99))
    }

    @Test
    fun `sitting is true for basic state 1 and 7 with zero gait and motion`() {
        assertTrue(RobotStatus.SITTING.isSitting)
        assertTrue(RobotStatus.SITTING_7.isSitting)
        assertFalse(RobotStatus.LONG_JUMP.isSitting) // (1, 0, 11) no es sentado
        assertFalse(RobotStatus.TORQUE_STAND_FLAT_SLOW.isSitting)
    }

    @Test
    fun `standing is true for torque-control and AI states`() {
        assertTrue(RobotStatus.TORQUE_STAND_FLAT_SLOW.isStanding)
        assertTrue(RobotStatus.STEPPING_FLAT_SLOW.isStanding)
        assertTrue(RobotStatus.AI_BASE.isStanding)
        assertFalse(RobotStatus.SITTING.isStanding)
        assertFalse(RobotStatus.PREPARE.isStanding)
    }

    @Test
    fun `telemetry exposes the resolved status`() {
        val sitting = RobotTelemetry(robotBasicState = 1, robotGaitState = 0, robotMotionState = 0)
        assertEquals(RobotStatus.SITTING, sitting.status)

        val aiStand = RobotTelemetry(robotBasicState = 16, robotGaitState = 18, robotMotionState = 1)
        assertEquals(RobotStatus.AI_STAND, aiStand.status)

        val uiState = RobotUiState(telemetry = aiStand)
        assertTrue(uiState.isStanding)
        assertFalse(uiState.isSitting)
    }

    @Test
    fun `gait mode ids map to every 1_2_5 command`() {
        assertEquals(0x21010300, GaitMode.FLAT_SLOW.protocolCode)
        assertEquals(0x21010307, GaitMode.FLAT_MEDIUM.protocolCode)
        assertEquals(0x21010303, GaitMode.FLAT_FAST.protocolCode)
        assertEquals(0x21010406, GaitMode.FLAT_CRAWL.protocolCode)
        assertEquals(0x21010402, GaitMode.RUG_GRIP.protocolCode)
        assertEquals(0x21010401, GaitMode.RUG_GENERAL.protocolCode)
        assertEquals(0x21010407, GaitMode.RUG_HSTEP.protocolCode)

        // fromId round-trip para todos los modos.
        GaitMode.entries.forEach { gait ->
            assertEquals(gait, GaitMode.fromId(gait.id))
        }
    }
}
