<p align="center">
  <img src="docs/logo.png" alt="Mangchi logo" width="128" />
</p>

<h1 align="center">Mangchi (망치)</h1>

<p align="center">
  <strong>Minecraft mods in your language</strong><br/>
  <em>모든 모드를 한국어로</em>
</p>

<p align="center">
  <a href="https://github.com/moru-gg/mangchi/actions/workflows/build.yml"><img src="https://github.com/moru-gg/mangchi/actions/workflows/build.yml/badge.svg" alt="Build" /></a>
  <a href="https://github.com/moru-gg/mangchi/releases/latest"><img src="https://img.shields.io/github/v/release/moru-gg/mangchi" alt="Release" /></a>
  <img src="https://img.shields.io/badge/Minecraft-1.12.2%20~%2026.3-62B47A" alt="Minecraft 1.12.2 ~ 26.3" />
  <img src="https://img.shields.io/badge/Loader-Forge%20%7C%20NeoForge%20%7C%20Fabric%20%7C%20Quilt-orange" alt="Forge, NeoForge, Fabric, Quilt" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-yellow.svg" alt="License: MIT" /></a>
  <a href="https://discord.gg/UBkvjNgvYX"><img src="https://img.shields.io/badge/Discord-5865F2?logo=discord&logoColor=white" alt="Discord" /></a>
</p>

<p align="center">
  <a href="README.md">한국어</a> | <strong>English</strong>
</p>

---

Mangchi is a Minecraft client mod that displays mods and modpacks in Korean. When the game starts, it checks the installed mods, downloads the translations published on [moru.gg](https://moru.gg) and applies them. No resource pack and no server installation are required.

Other languages work the same way, but only Korean translations have been published so far.

> **[Download](https://github.com/moru-gg/mangchi/releases/latest)** | **[FAQ](docs/faq_EN.md)** | **[moru app](https://github.com/moru-gg/moru-app)** | **[Discord](https://discord.gg/UBkvjNgvYX)**

<p align="center">
  <img src="docs/banner.png" alt="The first quest of Craft to Exile 2. Left: without Mangchi. Right: with Mangchi" width="800" />
</p>

## Features

### Translation
- Language files of mods and modpacks
- Quests: FTB Quests, Better Questing (1.12.2)
- Menus and guide books: FancyMenu, Patchouli, GuideME
- Text added with KubeJS
- Text hardcoded in mod classes (translations published for over 900 mods)
- Text in images, such as quest backgrounds and menu buttons

### Search
- Search by English name and by Korean initial consonants: `diamond`, `ㄷㅇㅇㅁㄷ` → 다이아몬드
- Supports JEI, EMI, REI, the creative search and the recipe book
- Tested with Sophisticated Backpacks and Nature's Compass on 1.21.1
- English names next to translated names: `다이아몬드 (Diamond)`

### Korean Input
- Korean input without lost letters in chat, signs, books and search fields
- Switched with the 한/영 key (right `Alt` on keyboards without a 한/영 key)

### Font
- Uses a font installed on the computer for the whole game
- Adjustable size, position and weight. Applied without a restart

### In-game Editing
- Press `F8` on a game screen and select a text to edit it
- Search and edit in the list of all translations
- Save, load and export edits

## Supported Versions

| Minecraft | Loader | Tested modpacks |
|---|---|---|
| 26.3 | NeoForge, Fabric | Vanilla Perfected |
| 26.2 | NeoForge, Fabric | Vanilla Perfected |
| 26.1.2 | NeoForge, Fabric | All the Mods 11, FTB Evolution 2 |
| 1.21.1 | Forge, NeoForge, Fabric, Quilt | All the Mods 10, COBBLEVERSE |
| 1.20.1 | Forge, NeoForge, Fabric, Quilt | Craft to Exile 2, Prominence II |
| 1.19.2 | Forge, Fabric | Cisco's Fantasy Medieval RPG |
| 1.18.2 | Forge, Fabric | Vault Hunters 3, DawnCraft, Create: Astral |
| 1.16.5 | Forge | Roguelike Adventures and Dungeons 2 |
| 1.12.2 | Forge | RLCraft, SkyFactory 4 |

All versions use the same jar. Tests were run on Linux and Windows. The game has not been run yet on macOS.

## Installation

1. Download `mangchi-0.1.1.jar` from [Releases](https://github.com/moru-gg/mangchi/releases/latest).
2. Delete the jar of an earlier version from the `mods` folder of the game.
3. Put the new file in the `mods` folder.
4. Start the game. Translations are applied automatically.

If the jars of two versions are in the folder, the earlier version runs or the game does not start.

Mods without a published translation can be translated with the [moru app](https://github.com/moru-gg/moru-app). From moru app 3.0, the result appears in the game immediately.

## Usage

| Key | Action |
|---|---|
| `F6` | Opens the Mangchi screen. Shows the original text while held |
| `F8` | Editing mode. "Translator tools" must be turned on in the settings. |

Keys used by other mods are avoided (`F6` to `F10`). The "Translations" button on the title screen and in the pause menu opens the same screen.

If "moru translations" is turned off in the settings, only the translations included in the mods are shown.

## For Modpack Authors

A `mangchi/settings.json` included in a modpack sets the defaults. All options are listed in [Modpack Settings](docs/modpack_EN.md).

```json
{
  "format": 1,
  "key": "F7",
  "off": ["button"]
}
```

## Network

| Host | When | Content |
|---|---|---|
| `files.moru.gg` | When the game starts, while it runs (at most once every 12 hours), when "Translations" is opened | Downloads translation files for the installed mods and fonts for translated images |
| `moru.gg` | When "Send" is pressed (after reconnecting if offline) | Report on a translation. The content is shown on the screen. |

- The download server (Cloudflare) can see the IP address, the Mangchi version and the requested files, and keeps a sample of the requests for up to 31 days.
- There is one translation file per mod, so the requests show which of the mods with a published translation are installed.
- The mod list, mod files, images, fonts and edited translations are not sent.

## Performance

Processing time per frame, measured in Craft to Exile 2 (1.20.1).

| Scene | Mangchi off | Mangchi on |
|---|---|---|
| World | 18.11 ms | 18.14 ms |
| Quest | 19.19 ms | 19.27 ms |
| Item description | 21.26 ms | 21.60 ms |

Measured on a Linux server without a GPU. Results depend on the computer.

## Known Issues

- Text that is drawn word by word is not translated.
- GuideME guide books do not show the original text while `F6` is held.
- 26.2, 26.3: quests and guide books could not be tested because no translations have been published for them.
- 1.16.5: Mangchi is missing from the Forge mod list.
- 1.12.2: Korean text uses the game's small font. An even GUI scale makes it sharper.

## Building

### Requirements
- Java 21
- Native library: Rust (rustup), Python 3, cargo-zigbuild, ziglang. For Windows also xwin

```bash
scan/natives.sh                 # Builds the native library (all platforms)
scan/natives.sh linux-x86_64    # Builds only the given platform
./gradlew build                 # Creates the jar in build/libs
```

A jar built without the native library does not translate hardcoded text and images.

## Project Structure

```
mangchi/
├── core/      # Translation download, resource pack generation
├── scan/      # Hardcoded text extraction, image rendering (Rust)
├── hook/      # Game and mod class transformation
├── ui/        # In-game screens
├── loader/    # Entry points for each loader (Fabric, Forge, NeoForge)
├── data/      # Test data
└── docs/      # Documentation
```

The extraction and rendering engine is shared with the moru app. Its source is in [`moru-core`](https://github.com/moru-gg/moru-app/tree/mangchi/crates/moru-core) and [`moru-recipe`](https://github.com/moru-gg/moru-app/tree/mangchi/crates/moru-recipe).

## Contributing

Contributions are welcome. Attach `logs/latest.log` to bug reports. See [CONTRIBUTING_EN.md](CONTRIBUTING_EN.md) for the development environment and the code structure. Translations are accepted on moru.gg, not in this repository.

## Special Thanks

- [TheOnlyMann](https://github.com/TheOnlyMann) (map translation)
- [StrawberrySushi_](https://github.com/Strawberry-Sushi) (modpack translation)
- Contributors who published translations on moru.gg. The rights to a translation belong to the person who published it.

## Third Party

- [Mod UI Fixes](https://github.com/Strawberry-Sushi/mod-ui-fixes-1.21.1/tree/v1.3.2) (MIT): parts of the screen fixes
- [Pretendard](https://github.com/orioncactus/pretendard) (OFL-1.1): UI font

Other libraries in the jar are listed in [THIRD_PARTY_NOTICES](THIRD_PARTY_NOTICES).

## Notice

NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.

## License

[MIT License](LICENSE) — Copyright (c) 2026 Moru contributors
