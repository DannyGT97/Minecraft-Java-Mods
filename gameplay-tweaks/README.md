# Gameplay Tweaks

A Fabric mod for Minecraft Java 26.4.1 with optional visual and gameplay convenience features.

## Features

- Disable terrain fog independently in the Overworld, Nether, and End.
- Fullbright lighting.
- Optional Bedrock-style reach-around block placement for bridging without sneaking. Slabs placed this way always go in the top half, level with the block you are bridging from. Placement still follows the world's and server's rules and permissions.
- Optional spawn-light mesh: a red or green grid on the ground around you that shows where hostile mobs can spawn (red) and where the light keeps them away (green), following the time of day and the torches you place. Its opacity is adjustable (10 to 100 %).
- Optional protection for budding amethyst: it cannot be broken by mistake in survival or adventure (creative is unaffected).
- Optional villager inventory window: look at a villager to see the crops, seeds, and food in its inventory.
- With Holoprint installed, bridging leaves alone the area in and around a hologram, where only Holoprint's assisted placement puts blocks.
- Optional renewable Trial Chamber vaults: after a cooldown, a vault rewards the same player again instead of only once per player forever. It works for regular and ominous vaults, and the cooldown is tracked per player and per vault. This used to be the separate Renewable Trial Chambers mod.

## Settings

Open **Mods > Gameplay Tweaks > Configure** with Mod Menu, or edit `config/gameplaytweaks.properties`. All options are off by default.

Villager inventory viewing works in singleplayer and multiplayer. In multiplayer, install Gameplay Tweaks on both the client and server; the server sends the selected villager's inventory only after validating that the villager is nearby and visible.

Settings from older versions are migrated from `config/visualtweaks.properties` to the new file on first launch after updating. The old file is left intact.

### Trial Chambers (renewable vaults)

The **Trial Chambers** category in the settings screen turns renewal on or off and sets the renewal time (presets from 5 to 120 real minutes; 40 minutes, or 2 in-game days, is the default). These two options are stored in `config/gameplaytweaks-server.properties`:

| Key | Default | Meaning |
| --- | --- | --- |
| `renewableVaults` | `false` | Turns renewal on or off. |
| `renewableVaultsCooldownTicks` | `48000` | Cooldown in game ticks (20 per second), from 20 to 8,760,000. |

The server controls vault rewards, so these settings apply to the server that owns the world: in singleplayer and LAN that is the game you are running, and on a dedicated server it is the server's own `config/gameplaytweaks-server.properties`. Clients do not need the mod for this feature. If `config/renewabletrialchambers.properties` from the old standalone mod exists and the new file does not, its `enabled` and `cooldownTicks` values are imported on first launch; the old file is left intact. Remove the old Renewable Trial Chambers JAR when you install this version (the two are declared incompatible).

Renewal never changes your world permanently. The mod never edits vanilla's own list of players who have claimed a vault: when a claim expires, the mod simply stops honouring it while the option is on, and the player stays in that list. The only extra data is when each player claimed each vault, stored as one extra value on the vault; vanilla ignores it and drops it the next time the chunk is saved. So when the option is off, or if you remove the mod, vaults behave exactly like vanilla: every player who ever claimed a vault, including those whose claim had already expired and was never used again, cannot claim it again. This was checked by renewing vaults, then loading the same world on the plain vanilla server. Claims made before the mod was installed have no recorded time, so they count as already expired and renew as soon as the option is turned on. Because expired claims are kept, vanilla's own limit of 128 remembered players per vault is reached sooner; when it is, the oldest claim is the one forgotten.

## Online play warning

Use the bridging feature and renewable vaults only in singleplayer or on small private servers where everyone involved agrees. Do not use them on large networks or on servers that disallow this kind of modification. Always follow the server's rules. Fog and fullbright are client-side visual options.

## Requirements

Minecraft 26.4.1, Fabric Loader 0.20.0 or newer, Fabric API, and Java 25. Mod Menu is optional and adds the settings button.

## Build

Run `gradlew.bat jar`. The JAR is written to `build/libs/gameplay-tweaks-26.4.1.jar`.

---

# Gameplay Tweaks

Mod Fabric para Minecraft Java 26.4.1 con funciones visuales y opciones de comodidad para jugar.

## Funciones

- Desactiva la niebla del terreno por separado en el Overworld, el Nether y el End.
- Iluminación Fullbright.
- Colocación opcional de bloques delante del jugador al hacer bridging, al estilo Bedrock y sin agacharse. Las losas siempre se colocan en la mitad superior, a la altura del bloque desde el que haces el bridging. La colocación sigue sujeta a las reglas y permisos del mundo o servidor.
- Malla de luz opcional: una cuadrícula roja o verde en el suelo a tu alrededor que muestra dónde pueden aparecer mobs hostiles (roja) y dónde la luz los impide (verde), según la hora del día y las antorchas que pongas. Su opacidad es ajustable (del 10 al 100 %).
- Protección opcional de la amatista en brote: no se puede romper por error en supervivencia ni aventura (el modo creativo no se ve afectado).
- Ventana opcional con el inventario del aldeano: míralo para ver los cultivos, semillas y comida que lleva.
- Con Holoprint instalado, el bridging deja en paz la zona dentro y alrededor de un holograma, donde solo la colocación asistida de Holoprint pone bloques.
- Cámaras (vaults) renovables de las Trial Chambers, opcional: pasado un tiempo de espera, una cámara vuelve a recompensar al mismo jugador en lugar de hacerlo una sola vez por jugador para siempre. Funciona con las cámaras normales y las ominosas, y el tiempo se cuenta por jugador y por cámara. Antes era el mod independiente Renewable Trial Chambers.

## Ajustes

Abre **Mods > Gameplay Tweaks > Configure** con Mod Menu o edita `config/gameplaytweaks.properties`. Todas las opciones vienen desactivadas por defecto.

La visualización del inventario funciona en mundos individuales y multijugador. En servidores, instala Gameplay Tweaks tanto en el cliente como en el servidor; el servidor solo envía el inventario del aldeano seleccionado después de comprobar que esté cerca y visible.

Al iniciar por primera vez tras actualizar, los ajustes de `config/visualtweaks.properties` se migran al nuevo archivo. El archivo antiguo se conserva.

### Cámaras de pruebas (vaults renovables)

La categoría **Cámaras de pruebas** (Trial Chambers) de la pantalla de ajustes activa o desactiva la renovación y fija el tiempo de renovación (opciones de 5 a 120 minutos reales; por defecto 40 minutos, es decir, 2 días de juego). Estas dos opciones se guardan en `config/gameplaytweaks-server.properties`:

| Clave | Por defecto | Significado |
| --- | --- | --- |
| `renewableVaults` | `false` | Activa o desactiva la renovación. |
| `renewableVaultsCooldownTicks` | `48000` | Tiempo de espera en ticks de juego (20 por segundo), de 20 a 8.760.000. |

El servidor controla las recompensas de las cámaras, así que estos ajustes se aplican al servidor que aloja el mundo: en un mundo individual o LAN es tu propio juego, y en un servidor dedicado es el `config/gameplaytweaks-server.properties` del servidor. Los clientes no necesitan el mod para esta función. Si existe `config/renewabletrialchambers.properties` del mod independiente anterior y el archivo nuevo todavía no, sus valores `enabled` y `cooldownTicks` se importan en el primer arranque; el archivo antiguo se conserva. Retira el JAR antiguo de Renewable Trial Chambers al instalar esta versión (los dos se declaran incompatibles).

La renovación nunca cambia el mundo de forma permanente. El mod no modifica nunca la lista de jugadores que han reclamado una cámara en vanilla: cuando una reclamación caduca, el mod simplemente deja de tenerla en cuenta mientras la opción está activa, y el jugador sigue en esa lista. El único dato extra es cuándo reclamó cada jugador cada cámara, guardado como un valor adicional en la propia cámara; vanilla lo ignora y lo descarta la próxima vez que se guarda el chunk. Por eso, con la opción desactivada o si quitas el mod, las cámaras se comportan exactamente como en vanilla: todo jugador que alguna vez reclamó una cámara, incluso aquellos cuya reclamación ya había caducado y no volvieron a usarla, no puede reclamarla de nuevo. Esto se comprobó renovando cámaras y cargando después el mismo mundo en el servidor vanilla puro. Las reclamaciones anteriores a la instalación del mod no tienen hora registrada, así que cuentan como ya caducadas y se renuevan en cuanto actives la opción. Como las reclamaciones caducadas se conservan, el límite de vanilla de 128 jugadores recordados por cámara se alcanza antes; cuando se alcanza, se olvida la reclamación más antigua.

## Aviso para jugar en línea

Usa el bridging y las cámaras renovables solo en un mundo individual o en servidores privados pequeños donde todas las personas implicadas estén de acuerdo. No los uses en redes grandes ni en servidores que no permitan este tipo de modificación. Respeta siempre las reglas del servidor. La niebla y Fullbright son opciones visuales del cliente.

## Requisitos

Minecraft 26.4.1, Fabric Loader 0.20.0 o posterior, Fabric API y Java 25. Mod Menu es opcional y añade el botón de ajustes.

## Compilar

Ejecuta `gradlew.bat jar`. El JAR se genera en `build/libs/gameplay-tweaks-26.4.1.jar`.
