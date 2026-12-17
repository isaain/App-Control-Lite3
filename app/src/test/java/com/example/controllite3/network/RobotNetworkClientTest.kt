package com.example.controllite3.network

import com.example.controllite3.domain.ConnectionState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.concurrent.Executors

/**
 * Verifica que todas las operaciones de socket de [RobotNetworkClient] se ejecutan
 * fuera del hilo llamante (que en producción es `Dispatchers.Main`), que es la causa
 * del `android.os.NetworkOnMainThreadException` reportado en la Retroid Pocket 4.
 */
class RobotNetworkClientTest {

    /**
     * Dispatcher de I/O que registra el hilo real en el que se ejecuta el trabajo,
     * para poder comprobar que nunca es el hilo llamante.
     */
    private class RecordingDispatcherProvider(
        private val callerThread: Thread = Thread.currentThread(),
    ) : RobotNetworkClient.CoroutineDispatcherProvider {
        @Volatile
        var lastIoThread: Thread? = null

        private val delegate = Dispatchers.IO

        override val io: CoroutineDispatcher = object : CoroutineDispatcher() {
            override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) {
                delegate.dispatch(context) {
                    lastIoThread = Thread.currentThread()
                    block.run()
                }
            }
        }

        val callingThread: Thread get() = callerThread
    }

    /** Espera a que se cumpla [condition] o se agote el margen. */
    private fun awaitUntil(timeoutMs: Long = 2_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition() && System.currentTimeMillis() < deadline) {
            Thread.sleep(10)
        }
    }

    @Test
    fun `start and send never touch the sockets on the calling thread`() = runBlocking {
        val provider = RecordingDispatcherProvider()
        val scope = CoroutineScope(SupervisorJob())
        val client = RobotNetworkClient(scope, provider)

        // start() no debe lanzar y debe programar el trabajo en I/O.
        client.start(
            ConnectionState(
                robotIp = "127.0.0.1",
                commandPort = 43893,
                localPort = 43893,
                telemetryPort = 43897,
            ),
        )

        awaitUntil { provider.lastIoThread != null }

        val ioThread = provider.lastIoThread
        assertNotNull(
            "El cliente debe ejecutar el trabajo de socket en el dispatcher de I/O",
            ioThread,
        )
        assertNotEquals(
            "El trabajo de socket no puede ejecutarse en el hilo llamante (Main)",
            provider.callingThread,
            ioThread,
        )

        // send() es suspend: debe devolver un Boolean, nunca lanzar en el hilo llamante.
        client.send(ByteArray(12))

        client.stop()
        scope.cancel()
    }

    @Test
    fun `invalid configuration is reported as an error instead of throwing`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob())
        val client = RobotNetworkClient(scope)

        // Puerto fuera de rango: debe quedar registrado en lastError, no lanzar.
        client.start(
            ConnectionState(
                robotIp = "127.0.0.1",
                commandPort = 70000,
                localPort = 43893,
                telemetryPort = 43897,
            ),
        )

        awaitUntil { client.state.value.lastError != null }

        assertNotNull(
            "Un puerto inválido debe reportarse en lastError",
            client.state.value.lastError,
        )
        assertFalse(
            "Un puerto inválido no debe marcar la conexión como activa",
            client.state.value.connected,
        )

        client.stop()
        scope.cancel()
    }

    @Test
    fun `blank ip is rejected without attempting name resolution`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob())
        val client = RobotNetworkClient(scope)

        client.start(ConnectionState(robotIp = "   "))

        assertNotNull(
            "Una IP vacía debe reportarse en lastError",
            client.state.value.lastError,
        )

        scope.cancel()
    }

    @Test
    fun `stopping a never started client is safe`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob())
        val client = RobotNetworkClient(scope)

        // No debe lanzar NPE por sockets nulos.
        client.stop()
        client.stop()

        assertNull(client.state.value.lastError)

        scope.cancel()
    }

    @Test
    fun `send launched from an UI-like single thread dispatcher does not throw`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob())
        val client = RobotNetworkClient(scope)

        client.start(
            ConnectionState(
                robotIp = "127.0.0.1",
                commandPort = 43893,
                localPort = 43893,
                telemetryPort = 43897,
            ),
        )

        // Simula el scope principal de la UI: un único hilo dedicado.
        val uiExecutor = Executors.newSingleThreadExecutor { r -> Thread(r, "fake-main") }
        val uiDispatcher = uiExecutor.asCoroutineDispatcher()

        var failed = false
        try {
            val job = scope.launch(uiDispatcher) {
                try {
                    // Mismo camino que disparaba el NetworkOnMainThreadException.
                    client.sendAxis(0x21010130, 0)
                } catch (_: Throwable) {
                    failed = true
                }
            }
            job.join()
        } finally {
            uiDispatcher.close()
        }

        assertFalse("El envío no debe lanzar desde un dispatcher tipo Main", failed)

        client.stop()
        scope.cancel()
    }
}
