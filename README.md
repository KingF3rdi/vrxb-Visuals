# vrxb Visuals

A client-side visual client for Minecraft **1.21.11**, built as a Fabric mod. It is styled after the crystal PvP clients you see on servers like WindSMP: glass HUD pills, a Spotify now-playing card with synced lyrics, custom nametags with totem pops, a glowing target box, and cosmetics.

Press **Right Shift** in game to open the client menu, or open it from **Mod Menu**. The key can be changed in Controls, under Miscellaneous.

## The menu

The menu looks like the HUD. Each category is a floating glass panel over the game, so you can watch the HUD change while you toggle things.

- **Click** a module to turn it on or off. Modules that are on are highlighted in the accent color.
- **Right-click** a module, or click its dots, to fold out its settings: switches, colors, and the time slider.
- **Drag** a panel by its header to move it. Click or right-click a header to collapse the panel. Positions are saved.
- The dock at the bottom opens **Edit HUD**, the **Items** screen, and the **Classic menu**, a single window with every setting and its description. **Reset panels** puts the panels back in a row.
- Hover a module to read what it does.

## What it does

**HUD.** Rounded glass pills drawn in real pixels, so the edges stay smooth at every GUI scale. Text uses Poppins.

- **FPS** with a heartbeat icon.
- **Ping and TPS**. Ping comes from the player list. TPS is measured from how often the server sends the world time, so it works on any server.
- **Clock and session**: local time (24-hour or 12-hour) and how long you have been playing.
- **Totem counter** above the hotbar. It turns yellow at two totems and red at zero.
- **Armor** in the bottom-right, with durability left on each piece.

Open **Edit HUD layout** from the menu to drag any widget. Widgets snap to the screen center, and **Reset layout** puts everything back.

**Animations** (on by default): song changes slide in and the cover fades in, each new lyric line rises into place, the totem counter pulses (and flashes red when a totem is used), and the target box snaps onto whoever you hit.

**Music and lyrics.**

- **Now playing card**: cover, title, artist, album, a progress bar, and a live equalizer. While nothing plays it says *Spotify not open*.
- **Player controls**: previous, play/pause, and next appear on the card while chat or the client menu is open, so you can click them. They are also in the Music panel, and you can bind keys to them in Controls.
- **Lyric line** under the card: the current line fills in the accent color as it is sung, with the previous and next lines on the sides.
- **Floating lyrics**: each new line appears at a random spot in the upper half of the screen in large type, fills in karaoke style, then fades out.

**Nametags.** Players get a rounded tag with their name. A cyan **V** sits beside anyone running vrxb Visuals (always on you; other players when the server also has the mod). A red pill with a totem icon counts their totem pops (`-3`) and flashes on each pop. The count resets when they die. The scoreboard line under the name, if the server sets one, shows under the tag. Turn on **Own nametag** to see yours in third person.

**Combat.**

- **Target box**: the last player or mob you hit gets a glowing box in the color you pick. It flashes when they take damage and fades out four seconds after your last hit.
- **Hitboxes**: players you can see get a soft glowing box. When one pops a totem, a gold burst grows out of it.
- **Outlines**: players you can see get a colored outline, or one that goes from green to red with their health.
- **Hit marker**: ticks spring out from the crosshair when you land a hit.
- **Damage numbers**: the damage floats up off whoever gets hurt.
- **Mobs too** adds hitboxes and outlines to mobs.

Hitboxes and outlines only show for players you have a clear line of sight to, and never for invisible players. They do not work through walls, so they are not an ESP.

**Cosmetics.** A red voxel Santa hat with a white brim, flapping bat wings, a halo, and a sparkle trail, each with its own color. Wings hide while you wear an elytra. Cosmetics are drawn on your client only, so other players do not see them. Press F5 to see them.

**World.** **Time changer** pins the sky to the time you pick on your client, for example the pink sunset at 18:30. The server time does not change.

**Items.** The Item Tweaks screen from the Items tab:

- **No pull-out**: chosen items skip the raise animation, including the totem raise.
- **Highlighter**: a solid or glowing tint for chosen items in inventories, on the hotbar, and on dropped items within 64 blocks.
- **Drop protection**: chosen items cannot be dropped from your client.
- **Armor HUD style**: list or hotbar layout, and durability as a number, a bar, or a percent.
- **Leave confirm**: Save and quit and Disconnect ask first.

Everything is kept in the `config/vrxb Visuals` folder: client settings in `client.json`, item settings in `items.json`, and cached cover art in `cache`. Settings from older versions are moved there on first launch.

## Where the music comes from

The client reads what your computer is playing. You do not need to log in or set up an API key.

| System | Source | Needs |
| --- | --- | --- |
| Windows 10/11 | System media controls (the same ones the volume flyout shows). Spotify comes first, then any other player. | Nothing. A PowerShell window may flash once when the game starts. |
| Linux | `playerctl` (MPRIS) | `playerctl` installed, for example `sudo apt install playerctl` |
| macOS | Spotify, then Apple Music, through AppleScript | Allow Minecraft to control Spotify or Music when macOS asks |

Synced lyrics come from [LRCLIB](https://lrclib.net). Songs that LRCLIB does not have time-synced lyrics for show *No synced lyrics for this song*. If the player does not give a cover, the client looks it up on Deezer, then on iTunes. A cover is only used if the artist and title match.

## Install

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) for Minecraft 1.21.11.
2. Install [Fabric API](https://modrinth.com/mod/fabric-api) for 1.21.11.
3. Put `vrxb-visuals-1.0.0.jar` in your `mods` folder.
4. Mod Menu is optional.

## Build

The mod runs on the Java 21 that Minecraft 1.21.11 uses. Building needs a Java 25 JDK, because current Fabric Loom requires it. The jar still targets Java 21.

```
cd "vrxb Visuals"
./gradlew build
```

The jar is written to `build/libs`. `./gradlew runClient` launches a client with the mod and Mod Menu.

Poppins is licensed under the SIL Open Font License; see `src/main/resources/POPPINS_OFL.txt`.
