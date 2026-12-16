# GenIA - Control Lite3

Aplicación Android nativa (Kotlin + Jetpack Compose) para el control remoto del
robot cuadrúpedo **DeepRobotics Lite3**, pensada para ejecutarse en una consola
portátil **Retroid Pocket 4 / 4 Pro** (Android 11/13, pantalla de 4.7" 1334x750
en horizontal).

## Características

- **HUD táctico oscuro** optimizado para pantalla pequeña en horizontal.
- **Entrada dual**:
  - Mando físico (`onGenericMotionEvent` + `onKeyDown`/`onKeyUp`): sticks,
    D-Pad, A/B/X/Y, L1/L2/R1/R2, Start/Select.
  - Táctil: controles `-`/`+` con entrada numérica absoluta y `SET` para los
    cinco parámetros (Forward/Lateral/Angular Velocity, Pan/Tilt Angle), botones
    de acción, selector de gait, configuración de IP/puertos y **parada de
    emergencia** siempre visible.
- **Modo inmersivo** a pantalla completa y orientación `sensorLandscape`.
- **Arquitectura MVVM** con corrutinas (`Dispatchers.IO` para red UDP,
  `StateFlow` para la UI).

## Protocolo UDP del Lite3

Toda la comunicación es **UDP little-endian**. La cabecera es de **12 bytes**:

```
offset 0   uint32 code            Identificador del comando
offset 4   uint32 paramters_size  Tamaño en bytes del payload (0 si type = 0)
offset 8   uint32 type            0 = simple command, 1 = complex command
offset 12  ...data                Solo si paramters_size > 0
```

### Direcciones y puertos

| Elemento | Valor por defecto | Configurable en la UI |
|---|---|---|
| IP del robot (motion host) | `192.168.1.120` | Sí |
| Puerto destino de comandos | `43893` | Sí |
| Puerto local de escucha | `43893` | Sí |
| Puerto de telemetría | `43897` | Sí |

> En el motion host, `~/jy_exe/conf/network.toml` debe apuntar a la IP estática
> de la Retroid Pocket para que llegue la telemetría (`target_port = 43897`,
> `local_port = 43893`).

### Comandos usados

| Función | Código | Type |
|---|---|---|
| Heartbeat (>= 2 Hz) | `0x21040001` | 0 |
| Eje X (avance / pitch) | `0x21010130` | 0 (int16) |
| Eje Y (lateral) | `0x21010131` | 0 (int16) |
| Giro (yaw / turn) | `0x21010135` | 0 (int16) |
| Velocidad X (complex) | `0x0140` | 1 (double, [-1.0, 1.0]) |
| Velocidad Y (complex) | `0x0145` | 1 (double, [-0.5, 0.5]) |
| Velocidad angular (complex) | `0x0141` | 1 (double, [-1.5, 1.5]) |
| Stand / Sit toggle | `0x21010202` | 0 |
| Pose Mode | `0x21010D05` | 0 |
| Move Mode | `0x21010D06` | 0 |
| Parada de emergencia | `0x21020C0E` | 0 |
| Parada con guardado | `0x21010C01` | 0 |
| AI Gaits: Basic / Fast / Jump / Stand | `0x2101052A` / `0x2101052E` / `0x21010529` / `0x2101052C` | 0 |
| Flat gait: Slow | `0x21010300` | 0 |
| Flat gait: Medium | `0x21010307` | 0 |
| Flat gait: Fast | `0x21010303` | 0 |
| Flat gait: Crawl | `0x21010406` | 0 |
| RUG gait: Grip | `0x21010402` | 0 |
| RUG gait: General | `0x21010401` | 0 |
| RUG gait: H-Step | `0x21010407` | 0 |
| Telemetría `RobotStateUpload` | `0x0901` | 1 (50 Hz) |

Deadzones de los ejes: X `[-6553, 6553]`, Y `[-12553, 12553]`, giro
`[-9553, 9553]`. El envío de ejes se hace a 20 Hz; timeouts: 250 ms en Move
Mode y 1 s en Pose Mode.

### Tabla de estados (2.2 Lookup Table for Robot Status)

El estado se resuelve con la terna `(robot_basic_state, robot_gait_state,
robot_motion_state)`:

| Terna | Estado |
|---|---|
| `(1, 0, 0)` | Sitting State |
| `(1, 0, 11)` | Performing Long Jump |
| `(4, 0, 0)` | Prepare State |
| `(5, 0, 0)` | Sit-to-Stand State |
| `(6, 0, 0)` | Torque-control standing, Flat gait Slow gear |
| `(6, 0, 1)` | Stepping Flat gait Slow gear / twisting body |
| `(6, 0, 2)` | Performing Twist |
| `(6, 0, 4)` | Performing Twist Jump |
| `(6, 2, 0)` | Torque-control standing, RUG gait General gear |
| `(6, 2, 1)` | Stepping RUG gait General gear |
| `(6, 4, 0)` | Torque-control standing, Flat gait Medium gear |
| `(6, 4, 1)` | Stepping Flat gait Medium gear |
| `(6, 5, 0)` | Torque-control standing, Flat gait Fast gear |
| `(6, 5, 1)` | Stepping Flat gait Fast gear |
| `(6, 6, 0)` | Torque-control standing, RUG gait Grip gear |
| `(6, 6, 1)` | Stepping RUG gait Grip gear |
| `(6, 12, 1)` | Performing Moonwalk |
| `(6, 13, 0)` | Torque-control standing, RUG gait H-Step gear |
| `(6, 13, 1)` | Stepping RUG gait H-Step gear |
| `(7, 0, 0)` | Sitting State |
| `(8, 0, 0)` | Lose Control Protection State |
| `(9, 0, 0)` | Posture Adjustment State |
| `(11, 0, 0)` | Flipping over state |
| `(16, 0, 1)` | AI state, AI base gait |
| `(16, 16, 1)` | AI state, AI jump gait |
| `(16, 18, 1)` | AI state, AI stand gait |
| `(16, 20, 1)` | AI state, AI fast gait |
| `(17, 0, 0)` | Reset-to-Zero State |
| `(18, 0, 0)` | Backflip State |
| `(20, 0, 0)` | Hello State |

`standUp()` y `sitDown()` consultan el estado antes de enviar el toggle
`0x21010202`: sentado cuando `robot_basic_state` es 1 o 7, de pie cuando es 6 o 16.

## Funciones de control y su protocolo

Cada función de `RobotController` (implementado por `RobotViewModel`) se traduce
en uno o varios datagramas UDP. Todas comparten:

- **Transporte:** UDP unicast al puerto destino `43893` (por defecto) sobre la IP
  del motion host.
- **Codificación:** little-endian, cabecera de 12 bytes (`code` + `paramters_size`
  + `type`), ver [Lite3Codec.kt](app/src/main/java/com/example/controllite3/protocol/Lite3Codec.kt).
- **Hilo:** el envío real ocurre siempre en `Dispatchers.IO`; las funciones de
  `RobotController` son *fire and forget* (no bloquean ni lanzan excepciones).

### Leyenda de columnas

- **Comando:** código hexadecimal que viaja en los 4 primeros bytes de la trama.
- **Type:** `0` = simple command (`paramters_size = 0`, sin payload),
  `1` = complex command (con payload binario).
- **Payload:** forma en que se codifica el valor dentro de la trama.

### `setVelocity(vel_f, vel_l, vel_a)`

| Característica | Valor |
|---|---|
| Origen | Stick izquierdo (avance/lateral) + stick derecho (giro), o casillas `-`/`+`/`SET` de la UI |
| Rango de entrada | `[-1.0, 1.0]` normalizado (la UI es agnóstica al modo) |
| Frecuencia de envío | **20 Hz** (cada `AXIS_SEND_INTERVAL_MS = 50 ms`) |
| Timeout del firmware | 250 ms en Move Mode / AI State, 1 s en Pose Mode |
| Disparo | No envía nada por evento: registra la intención y el bucle de `startAxisSender()` la reenvía |

**Ruta AXIS (Move Mode / AI State, por defecto):**

| Eje | Comando | Type | Payload |
|---|---|---|---|
| `vel_f` → avance | `0x21010130` | 0 | `int16` en `[-32767, 32767]` |
| `vel_l` → lateral | `0x21010131` | 0 | `int16` en `[-32767, 32767]` |
| `vel_a` → giro | `0x21010135` | 0 | `int16` en `[-32767, 32767]` |

El valor normalizado se convierte con `Lite3Codec.normalizeAxis()`: se aplica la
deadzone del protocolo (X `6553`, Y `12553`, giro `9553`), por debajo se envía `0`
y por encima se reescala el resto a `[-32767, 32767]`.

**Ruta COMPLEX (modo `DriveMode.COMPLEX`):**

| Eje | Comando | Type | Payload | Rango físico |
|---|---|---|---|---|
| `vel_f` | `0x0140` | 1 | `double` (8 bytes) | `[-1.0, 1.0]` |
| `vel_l` | `0x0145` | 1 | `double` (8 bytes) | `[-0.5, 0.5]` |
| `vel_a` | `0x0141` | 1 | `double` (8 bytes) | `[-1.5, 1.5]` |

### `setBodyOrientation(pan, tilt)`

| Característica | Valor |
|---|---|
| Origen | `L2` + stick derecho, o casillas `Pan Angle` / `Tilt Angle` |
| Rango de entrada | `[-1.0, 1.0]` (se aplica `coerceIn`) |
| Comando de cambio de modo | `0x21010D05` (Pose Mode), **solo la primera vez** |
| Frecuencia de envío | 20 Hz, igual que `setVelocity` |

| Eje | Comando | Type | Payload |
|---|---|---|---|
| `pan` → yaw | `0x21010135` | 0 | `int16` |
| `tilt` → pitch | `0x21010130` | 0 | `int16` |

En Pose Mode los mismos códigos de eje que las velocidades se **reinterpretan**
como orientación del torso. La primera vez que `pan` o `tilt` son distintos de 0
se envía una única vez `0x21010D05` y se marca `poseMode = true`.

### `standUp()` / `sitDown()`

| Característica | Valor |
|---|---|
| Comando | `0x21010202` (Stand/Sit **toggle**) |
| Type | 0 |
| Lógica previa | Consulta la telemetría antes de enviar |

Es un toggle, así que se decide con la tabla 2.2:

- `standUp()` **no** envía si `robot_basic_state` es 6 o 16 (ya de pie / AI).
- `sitDown()` **no** envía si `robot_basic_state` es 1 o 7 (ya sentado/echado).
- Si no hay telemetría reciente (`lastTelemetryAtMs == 0`), se envía igualmente.

### `setGaitMode(mode)`

| Característica | Valor |
|---|---|
| Origen | Chips de la UI, `X`/`R1` (siguiente) y `Y`/`L1` (anterior) |
| Requiere conexión | Sí |

**AI Gaits** — se envía un único comando simple (`type = 0`):

| Gait | Comando |
|---|---|
| Basic | `0x2101052A` |
| Fast | `0x2101052E` |
| Jump | `0x21010529` |
| Stand (AI) | `0x2101052C` |

**Gaits de Move Mode** — se envía **primero** `0x21010D06` (Move Mode) y **después** el comando del gait (ambos `type = 0`):

| Gait | Comando |
|---|---|
| Flat Slow | `0x21010300` |
| Flat Medium | `0x21010307` |
| Flat Fast | `0x21010303` |
| Flat Crawl | `0x21010406` |
| RUG Grip | `0x21010402` |
| RUG General | `0x21010401` |
| RUG H-Step | `0x21010407` |

El cambio de gait también pone `poseMode = false`.

### `emergencyStop()`

| Característica | Valor |
|---|---|
| Comando | `0x21020C0E` |
| Type | 0 |
| Se envía siempre | Sí, incluso sin telemetría ni conexión confirmada |
| Efecto local | Pone a cero `velocity` y `orientation`, marca `emergencyStopped = true` y `poseMode = false` |

Mientras `emergencyStopped` esté activo, `setVelocity` y `setBodyOrientation` no
hacen nada y el bucle de ejes no envía. Se rearma con `clearEmergencyStop()`
(botón `RE-ARM` del HUD, sin comando UDP).

### `stopAndSave()`

| Característica | Valor |
|---|---|
| Comando | `0x21010C01` |
| Type | 0 |
| Efecto local | Pone `velocity` a cero |

Parada ordenada con guardado y salida del programa de movimiento.

### `connect(...)` / `disconnect()`

No envían comandos de control, pero gestionan el transporte:

| Acción | Protocolo |
|---|---|
| `connect` | Resuelve la IP (`InetAddress.getByName`), abre socket UDP efímero de envío, hace `bind` del puerto local con `reuseAddress = true` |
| Heartbeat | `0x21040001`, `type = 0`, cada `400 ms` (>= 2 Hz, evita el timeout del robot) |
| Escucha | `RobotStateUpload` `0x0901`, `type = 1`, 50 Hz en el puerto de telemetría |
| `disconnect` | Cancela heartbeat y recepción, cierra ambos sockets |

### Resumen rápido

| Función | Comando(s) | Type |
|---|---|---|
| `setVelocity` (AXIS) | `0x21010130`, `0x21010131`, `0x21010135` | 0 (int16) |
| `setVelocity` (COMPLEX) | `0x0140`, `0x0145`, `0x0141` | 1 (double) |
| `setBodyOrientation` | `0x21010D05` + `0x21010135`, `0x21010130` | 0 |
| `standUp` / `sitDown` | `0x21010202` | 0 |
| `setGaitMode` (AI) | `0x2101052A` / `2E` / `29` / `2C` | 0 |
| `setGaitMode` (Move) | `0x21010D06` + `0x21010300` / `0307` / `0303` / `0406` / `0402` / `0401` / `0407` | 0 |
| `emergencyStop` | `0x21020C0E` | 0 |
| `stopAndSave` | `0x21010C01` | 0 |
| Heartbeat (automático) | `0x21040001` | 0 |
| Telemetría (entrante) | `0x0901` | 1 |

## Mapeo del mando físico

| Control | Acción |
|---|---|
| Left Stick | Avance (Y) + lateral (X) |
| Right Stick | Giro (X) |
| L2 + Right Stick | Pan (X) y tilt (Y) de la pose |
| A | Pararse (`standUp`) |
| B | Sentarse (`sitDown`) |
| X / R1 | Siguiente gait |
| Y / L1 | Gait anterior |
| R2 / Select | Parada de emergencia |
| Start | Alternar Pose Mode |

## Estructura del proyecto

```
app/src/main/java/com/example/controllite3/
├── MainActivity.kt                Modo inmersivo + gamepad + Compose
├── domain/                        Modelos, enums, RobotController, RobotStatus, telemetría
├── protocol/                      Lite3Protocol (códigos) + Lite3Codec (binario)
├── network/                       RobotNetworkClient (UDP, heartbeat, escucha)
├── input/                         GamepadInputHandler (Retroid Pocket 4)
├── viewmodel/                     RobotViewModel (MVVM, implements RobotController)
└── ui/
    ├── components/                GeniaLogo (drawable real)
    ├── screen/                    RobotControlScreen (HUD)
    └── theme/                     Color, Theme, Type
```

## Recursos gráficos

- `res/drawable/genia_logo.png` — logotipo oficial de GenIA (original, sin redibujar).
- `res/drawable/genia_logo_dark.png` — variante sobre fondo gris.
- `res/drawable/ic_launcher_foreground.png` — recorte del átomo del logo original
  para el icono adaptativo.
- `res/mipmap-*/ic_launcher*.png` — iconos por densidad generados del logo original.

## Compilación

```bash
./gradlew app:assembleDebug
./gradlew app:testDebugUnitTest
```
