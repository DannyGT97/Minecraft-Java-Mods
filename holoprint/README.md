# Holoprint

[Leer en español](README.es.md)

A client-side Fabric mod for Minecraft 26.4.1 that turns schematics into holograms you can fly around, move, check and build from. Think Litematica, but simpler: a free camera, a hotbar full of tools, and nothing to configure before you start.

Holoprint is client-only. It does not need to be installed on the server.

![A schematic shown as a hologram in the world](docs/images/01-hologram.jpg)

## Features

- **Loads schematics.** `.litematic`, Sponge `.schem` and legacy `.schematic` files from the `schematics` folder. Litematica files from older Minecraft versions are updated on load.
- **Shows them as a hologram.** Translucent ghost blocks with a blue outline on every block (it can be turned off or recoloured in the settings). Big builds stay smooth because the models are kept on the GPU.
- **Free camera.** Press `M` and fly around your build without moving your character. Press `M` again to leave.
- **Move, rotate and mirror.** The hologram follows your pointer, a click pins it, and `R` / `Z` rotate and mirror it.
- **Checks what you have built.** Blocks that are missing show as ghosts; blocks that are wrong are outlined in red.
- **Assisted placement.** Aim at the hologram and place: the block goes in with the right state and orientation.
- **Layers.** Look at one layer at a time, and step up and down through the build. Each placement keeps its own layer.
- **Material list** for every placement, sortable (most or fewest missing or needed, by name) and pinnable on the screen (top right, works outside the editor too; assign a key in the settings).
- **Several placements at once.** Each one can be hidden, locked or removed on its own. A placement is marked as complete when everything is built (or by hand, with its box in the list): it stops being drawn and stays in the list as a reference; untick it to edit it again.
- **Replace blocks.** Swap a material of the hologram for another block (or for air, water or lava) to see the build in a different palette before you start. It only changes the hologram, never the world or the file.
- **Selection, copy, paste, delete and save.** Select an area of the world, copy it, paste it as a new hologram, or save it as a schematic.
- **Build (needs cheats).** Build a whole placement in one go, or move a real area with `/clone`.

## Tools on the hotbar

In the free camera the hotbar becomes the editor's toolbar. Use the number keys or the mouse wheel to pick a tool, and the use click to activate it. Your own selected slot is never touched.

![The editing tools on the hotbar, with the legend of the Build tool](docs/images/02-hotbar-build.jpg)

| Slot | Main page | Editing folder (slot 1) |
|---|---|---|
| 1 | Editing tools (shows the active mode) | Move |
| 2 | Load a schematic | Select |
| 3 | Placements | Copy |
| 4 | Material list | Delete |
| 5 | Layers | Build |
| 6 | Area editor | |
| 7 | Settings | |
| 9 | | Back |

While a tool is highlighted, the keys that go with it are shown above the hotbar, using the keys you have set in the game's controls. A tool that cannot be used (Move and Build with no active placement) is skipped by the wheel and the keys, and the legend says why in yellow. `Ctrl` + wheel (or `,` and `.`) changes the flying speed. The tools can be put back in the old place, a menu opened from the free camera, by turning off the hotbar tools in the settings.

## Layers

Show a single layer of a build, then step through it, to see exactly where every block goes.

![Showing a single layer of a build](docs/images/03-layers.jpg)

## Windows

Everything that needs more than a click opens in a window, and closing it takes you back to the camera.

| | |
|---|---|
| ![Material list](docs/images/04-materials.jpg) | ![Schematic placements](docs/images/05-placements.jpg) |
| ![Loading a schematic](docs/images/06-load.jpg) | ![Area editor](docs/images/07-area-editor.jpg) |

The area editor is for typing the two corners of an area by hand when you want an exact one.

![Settings](docs/images/08-settings.jpg)

## Checking a build

As you build, what already matches the hologram disappears and what is left stays as a ghost. A block that is there but is not the one the schematic asks for is outlined in red.

![A half-built hut: matching blocks are hidden, two wrong blocks are outlined in red](docs/images/09-verify.jpg)

The game only knows the world near the player, and the free camera can look much farther. What is out of that reach cannot be checked: the placement's row says how many blocks are unchecked and, if you know it is done, its "Mark as complete" box finishes it.

## Pinned materials

Pin the material list to the screen (top right) and it keeps counting as you play, even outside the editor: what is still missing, and how much of it you already carry.

![The material list pinned on the screen](docs/images/10-pinned-materials.jpg)

## Replace blocks

Want the same build in another wood? Open the material list of a placement, press **Replace blocks…**, pick a material and press **Choose new block** (type to search; water and lava are there too), then **Replace all**. **Remove all** swaps it for air. The row shows `Old xN → New xN`, **Keep facing** keeps stairs, logs and the like pointing the same way, and **Restore original** undoes it.

| | |
|---|---|
| ![Replace blocks window](docs/images/11-replace-window.jpg) | ![Picking the new block](docs/images/12-replace-picker.jpg) |
| ![A replacement ready to apply](docs/images/13-replace-ready.jpg) | ![The result: the world still has the old blocks, so they show as wrong](docs/images/14-replace-result.jpg) |

It only changes the hologram: it never touches the world or the schematic file. Blocks you had already built with the old material now show as wrong (red), so you can fix them by hand.

## Controls

All of them are normal key bindings, so you can change them in the game's controls screen.

| Key | Action |
|---|---|
| `M` | Open / close the free camera |
| `1`-`9`, wheel | Pick a tool on the hotbar |
| Click | Use the tool; with Move, pin or pick up the hologram |
| `R` / `Z` | Rotate / mirror |
| Arrow keys, `Page Up` / `Page Down` | Nudge the hologram one block |
| `N` | Change the editing mode (Move, Select, Copy, Delete, then Build) |
| `B` | Build the placement you point at (needs cheats) |
| `J` | Material list |
| Numpad `+` / `-` / `*` | Layer up / down / all or one |
| `Ctrl` + `C` / `X` / `V` | Copy / cut / paste |
| `Backspace` | Cancel |
| `Esc` | Cancel what you are doing (a move, a selection, a copy in hand); with nothing to cancel it opens the pause menu |

With assisted placement on and a block in your hand, clicking a chest, a table or a sign of a hologram does not open it (as in Litematica): use it with an empty hand, or turn assisted placement off.

If you also have Litematica installed, some of its default keys (for example the numpad `-`) are used by both mods; change one of them in the controls screen.

## Controller (Controlify)

With [Controlify](https://modrinth.com/mod/controlify) installed, Holoprint works with a controller too. It is optional, and nothing changes while you use the keyboard and mouse: it only takes effect while a controller is connected and Controlify's input mode is the controller.

- **Sticks, jump and sneak** fly the camera, as they walk the player. The **triggers** are the click (attack = left click, use = right click).
- **The bumpers** move along the tools on the hotbar (and the hotbar buttons pick one), without touching your own slot.
- **B** opens the editor. Inside it cancels what you are doing (a move, a selection, a copy in hand) and, with nothing to cancel, closes it, like Esc. **D-pad left** rotates the hologram.
- **B** also closes a window (the settings, the material list...), like Esc.
- **Keyboard and controller are set apart.** With a controller connected, the Controls list in Holoprint's settings has two columns per action: the key and the controller button. Click the second one and press the button you want; Reset puts both back.
- **Every other action** (mirror, nudge, layers, material list, build, copy, cut, paste...) is in Controlify's controls under **Holoprint**, ready to get a button, and can be put in its radial menu. Copy, cut and paste need no Ctrl on a controller.
- The key legends show the controller's button instead of the key while you use the controller.

## Install

1. Install [Fabric Loader](https://fabricmc.net/) and the Fabric API for Minecraft 26.4.1.
2. Put `holoprint-26.4.1-beta.1.jar` in your `mods` folder.
3. Put your schematics in the `schematics` folder of the game and press `M` in a world.

## Build from source

On Windows run `gradlew.bat build` (`./gradlew build` elsewhere). The mod is left in `build/libs/holoprint-26.4.1-beta.1.jar`.

## Status

**Beta.** The current version is `26.4.1-beta.1`: the version number carries the Minecraft version it is made for (26.4.1), and the `-beta` suffix will be dropped when it is published for real. Expect rough edges and please report them in the [issues](https://github.com/DannyGT97/Minecraft-Java-Mods/issues).
