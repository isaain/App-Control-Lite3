package com.example.controllite3.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Tests del codec: verifican el layout binario little-endian de la cabecera de
 * 12 bytes, el empaquetado de ejes y el parseo de `RobotStateUpload`.
 */
class Lite3CodecTest {

    @Test
    fun `simple command has 12 byte header with type 0 and size 0`() {
        val frame = Lite3Codec.simpleCommand(Lite3Protocol.CMD_HEARTBEAT)

        assertEquals(12, frame.size)
        val buffer = ByteBuffer.wrap(frame).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(Lite3Protocol.CMD_HEARTBEAT, buffer.int)
        assertEquals(0, buffer.int)
        assertEquals(0, buffer.int)
    }

    @Test
    fun `heartbeat code is 0x21040001`() {
        assertEquals(0x21040001, Lite3Protocol.CMD_HEARTBEAT)
        assertEquals(0x21020C0E, Lite3Protocol.CMD_EMERGENCY_STOP)
        assertEquals(0x21010202, Lite3Protocol.CMD_STAND_SIT_TOGGLE)
    }

    @Test
    fun `axis command stores int16 in value field and keeps type 0`() {
        val frame = Lite3Codec.axisCommand(Lite3Protocol.CMD_AXIS_X, 16384)

        assertEquals(12, frame.size)
        val buffer = ByteBuffer.wrap(frame).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(Lite3Protocol.CMD_AXIS_X, buffer.int)
        assertEquals(16384, buffer.short.toInt())
        assertEquals(0, buffer.short.toInt()) // padding
        assertEquals(0, buffer.int) // type simple
    }

    @Test
    fun `axis command clamps values outside the protocol range`() {
        val frame = Lite3Codec.axisCommand(Lite3Protocol.CMD_AXIS_X, 999_999)
        val buffer = ByteBuffer.wrap(frame).order(ByteOrder.LITTLE_ENDIAN)
        buffer.int // code
        assertEquals(Lite3Protocol.AXIS_MAX.toShort(), buffer.short)
    }

    @Test
    fun `complex double command declares 8 byte payload with type 1`() {
        val frame = Lite3Codec.complexDoubleCommand(Lite3Protocol.CMD_COMPLEX_X, 0.75)

        assertEquals(20, frame.size)
        val buffer = ByteBuffer.wrap(frame).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(Lite3Protocol.CMD_COMPLEX_X, buffer.int)
        assertEquals(8, buffer.int) // paramters_size
        assertEquals(1, buffer.int) // type complex
        assertEquals(0.75, buffer.double, 0.0)
    }

    @Test
    fun `normalizeAxis returns zero inside the deadzone`() {
        assertEquals(0, Lite3Codec.normalizeAxis(0f, Lite3Protocol.DEADZONE_X))
        // 0.1 * 32767 = 3276 < 6553
        assertEquals(0, Lite3Codec.normalizeAxis(0.1f, Lite3Protocol.DEADZONE_X))
    }

    @Test
    fun `normalizeAxis rescales values outside the deadzone to full range`() {
        val value = Lite3Codec.normalizeAxis(1f, Lite3Protocol.DEADZONE_X)
        assertEquals(Lite3Protocol.AXIS_MAX, value)

        val negative = Lite3Codec.normalizeAxis(-1f, Lite3Protocol.DEADZONE_X)
        assertEquals(-Lite3Protocol.AXIS_MAX, negative)
    }

    @Test
    fun `normalizeAxis clamps out of range input`() {
        assertEquals(Lite3Protocol.AXIS_MAX, Lite3Codec.normalizeAxis(5f, Lite3Protocol.DEADZONE_X))
        assertEquals(-Lite3Protocol.AXIS_MAX, Lite3Codec.normalizeAxis(-5f, Lite3Protocol.DEADZONE_X))
    }

    @Test
    fun `parseStateUpload reads the documented fields in order`() {
        // Payload segun el struct RobotStateUpload:
        // 3 int32 (basic/gait/policy) + 3 float rpy + 3 float rpyVel
        // + 3 float xyzAcc + 3 float posWorld + 3 float velWorld
        // + 3 float velBody + 4 int32 + 1 float battery + 5 int32
        // + 2 float ultrasound
        val payload = ByteBuffer.allocate(3 * 4 + 11 * 3 * 4 + 4 * 4 + 4 + 5 * 4 + 2 * 4)
            .order(ByteOrder.LITTLE_ENDIAN)
            .apply {
                putInt(6) // basic state = torque stand
                putInt(0) // gait state
                putInt(0) // policy state
                putFloat(1.5f); putFloat(-2.5f); putFloat(90f) // rpy
                putFloat(0.1f); putFloat(0.2f); putFloat(0.3f) // rpy vel
                putFloat(0f); putFloat(0f); putFloat(9.8f) // acc
                putFloat(1f); putFloat(2f); putFloat(3f) // pos world
                putFloat(0.5f); putFloat(0f); putFloat(0f) // vel world
                putFloat(0.4f); putFloat(0f); putFloat(0f) // vel body
                putInt(1) // touch_down_and_stair_trot
                putInt(0) // is_charging
                putInt(3) // error_state
                putInt(1) // robot_motion_state
                putFloat(87.5f) // battery_level
                putInt(5) // task_state
                putInt(0) // is_robot_need_move
                putInt(0) // zero_position_flag
                putInt(1) // is_after_first_start
                putInt(0) // is_voice_ctrl_enable
                putFloat(1.2f); putFloat(1.3f) // ultrasound
            }
            .array()

        val telemetry = Lite3Codec.parseStateUpload(payload, 0, payload.size)

        assertEquals(6, telemetry.robotBasicState)
        assertEquals(0, telemetry.robotGaitState)
        assertEquals(0, telemetry.robotPolicyState)
        assertEquals(1.5f, telemetry.rpy[0], 0f)
        assertEquals(-2.5f, telemetry.rpy[1], 0f)
        assertEquals(90f, telemetry.rpy[2], 0f)
        assertEquals(0.1f, telemetry.rpyVel[0], 0f)
        assertEquals(9.8f, telemetry.xyzAcc[2], 0f)
        assertEquals(3f, telemetry.posWorld[2], 0f)
        assertEquals(0.5f, telemetry.velWorld[0], 0f)
        assertEquals(0.4f, telemetry.velBody[0], 0f)
        assertEquals(1, telemetry.touchDownAndStairTrot)
        assertEquals(0, telemetry.isCharging)
        assertEquals(3, telemetry.errorState)
        assertEquals(1, telemetry.robotMotionState)
        assertEquals(87.5f, telemetry.batteryLevel, 0f)
        assertEquals(5, telemetry.taskState)
        assertEquals(0, telemetry.isRobotNeedMove)
        assertEquals(0, telemetry.zeroPositionFlag)
        assertEquals(1, telemetry.isAfterFirstStart)
        assertEquals(0, telemetry.isVoiceCtrlEnable)
        assertEquals(1.2f, telemetry.ultrasound[0], 0f)
        assertEquals(1.3f, telemetry.ultrasound[1], 0f)
    }

    @Test
    fun `parse recognizes a state upload frame`() {
        val payload = ByteBuffer.allocate(3 * 4)
            .order(ByteOrder.LITTLE_ENDIAN)
            .apply {
                putInt(2) // sit
                putInt(0)
                putInt(0)
            }
            .array()

        val frame = Lite3Codec.complexCommand(Lite3Protocol.CODE_ROBOT_STATE_UPLOAD, payload)
        val parsed = Lite3Codec.parse(frame)

        assertTrue(parsed is Lite3Codec.Parsed.StateUpload)
        assertEquals(2, (parsed as Lite3Codec.Parsed.StateUpload).telemetry.robotBasicState)
    }

    @Test
    fun `parse rejects a short datagram`() {
        assertEquals(Lite3Codec.Parsed.Invalid, Lite3Codec.parse(byteArrayOf(1, 2, 3)))
    }

    @Test
    fun `parse reports unknown codes without failing`() {
        val frame = Lite3Codec.simpleCommand(0x12345678)
        val parsed = Lite3Codec.parse(frame)
        assertTrue(parsed is Lite3Codec.Parsed.Unknown)
    }

    @Test
    fun `parse tolerates a truncated state upload payload`() {
        // Solo llegan los tres primeros int32 del payload.
        val payload = ByteBuffer.allocate(12)
            .order(ByteOrder.LITTLE_ENDIAN)
            .apply {
                putInt(1)
                putInt(2)
                putInt(3)
            }
            .array()
        val frame = Lite3Codec.complexCommand(Lite3Protocol.CODE_ROBOT_STATE_UPLOAD, payload)

        val parsed = Lite3Codec.parse(frame)
        assertTrue(parsed is Lite3Codec.Parsed.StateUpload)
        val telemetry = (parsed as Lite3Codec.Parsed.StateUpload).telemetry
        assertEquals(1, telemetry.robotBasicState)
        assertEquals(0f, telemetry.batteryLevel, 0f)
    }
}
