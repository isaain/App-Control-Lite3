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
