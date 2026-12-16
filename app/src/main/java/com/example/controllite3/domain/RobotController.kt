package com.example.controllite3.domain

/**
 * Contrato de control del DeepRobotics Lite3.
 *
 * Desacopla la UI/gamepad del transporte (UDP) y del protocolo. Las funciones son
 * "fire and forget": no bloquean ni devuelven resultado; el estado real se observa
 * a través de [RobotViewModel.uiState][com.example.controllite3.viewmodel.RobotViewModel].
 *
 * Los valores normalizados están en [-1, 1] salvo que se indique lo contrario.
 */
interface RobotController {

    /**
     * Configura la velocidad del cuerpo.
     *
     * @param vel_f velocidad frontal, mapeada al eje Y del stick izquierdo.
     * @param vel_l velocidad lateral, mapeada al eje X del stick izquierdo.
     * @param vel_a velocidad angular / giro, mapeada al eje X del stick derecho.
     */
    fun setVelocity(vel_f: Float, vel_l: Float, vel_a: Float)

    /** Pide al robot que se ponga de pie. */
    fun standUp()

    /** Pide al robot que se siente / se eche. */
    fun sitDown()

    /**
     * Cambia el modo de caminata.
     * @param mode identificador de [GaitMode.id].
     */
    fun setGaitMode(mode: Int)

    /**
     * Inclinación y rotación del cuerpo sin desplazarse (gimbal del torso).
     *
     * @param pan giro lateral / yaw, en [-1, 1].
     * @param tilt giro vertical / pitch, en [-1, 1].
     */
    fun setBodyOrientation(pan: Float, tilt: Float)

    /** Parada de emergencia inmediata: corta los motores por software. */
    fun emergencyStop()
}
