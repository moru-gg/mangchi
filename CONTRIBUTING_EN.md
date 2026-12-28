# Contributing to Mangchi

[한국어](CONTRIBUTING.md) | **English**

Bug reports, support for more mods and support for more game versions are welcome. Translations are made with the [moru app](https://github.com/moru-gg/moru-app) and corrected on [moru.gg](https://moru.gg).

Questions are answered in Korean and English in [Issues](https://github.com/moru-gg/mangchi/issues) and on [Discord](https://discord.gg/UBkvjNgvYX).

## Bug Reports

Include the following in an [issue](https://github.com/moru-gg/mangchi/issues). For text that is untranslated or displayed incorrectly, a screenshot is enough.

- Game version, loader, name of the mod or modpack
- Screenshot of the problem
- For crashes, the newest file in `crash-reports` and `logs/latest.log`

## Development Environment

```bash
git clone https://github.com/moru-gg/mangchi.git
cd mangchi
./gradlew build     # Windows: .\gradlew build
```

Building and testing do not require the game or any mod. See the [README](README_EN.md#building) for the requirements and the native library. Without the native library, the related tests in `scan` are skipped.

## Code Structure

The purpose of each folder is listed in the [README](README_EN.md#project-structure).

- `core`, `scan` and `ui` are mostly Kotlin, `hook` and `loader` are Java.
- All game versions use the same jar, so the code must run on Java 8.
- `core` does not reference classes of the game or of a loader.
- Screen code that differs between game versions is in `ui/src/<version>`.

| Folder | Target |
|---|---|
| `loader/fabric` | Fabric, Quilt |
| `loader/launchwrapper` | Forge (1.12.2) |
| `loader/modlauncher` | Forge (1.16.5 and later), NeoForge (1.21.1 and earlier) |
| `loader/neoforge` | NeoForge (26.1 and later) |

## Adding Support for a Mod

A `ClassRewriter` transforms a class before the game loads it. It finds the place where a text is read and inserts a call for the translation directly after it. A short example is `SplashRewriter` in `hook/src/main/java/gg/moru/mangchi/modpack` with its test.

1. Find the place where the mod reads the text, in its source or with a decompiler.
2. Write a `ClassRewriter`. One for a specific mod belongs in `hook/src/main/java/gg/moru/mangchi/mods`.
   - `wants`: selects the target class by name.
   - `rewrite`: transforms the class. If the structure is not as expected, it throws an exception that states the reason. The exception is logged and the class stays unchanged.
3. Register it in `Start.all`.
4. Write a test with `StandIn`. A class with the same name and structure as the class of the mod, written by hand in a few lines, is compiled, transformed and run.

The implementation must meet the following conditions.

- A translation is displayed only if the English text is identical to the text that was translated.
- After an error, the game keeps running and the text is displayed in English.
- `rewrite` is called for tens of thousands of classes. It returns as early as possible for other classes.

### Names of Game Classes

The names of game classes differ between loaders. `hook/places/<version>.txt` contains the Mojang names. `./gradlew :hook:places` generates a table that includes the Forge and Fabric names and checks the transformations against the real game classes. The following command shows all three names. It requires Python 3 and downloads the game on the first run.

```bash
python3 ui/names.py 1.20.1 SplashManager
```

## Adding a Game Version

A version is added to the supported versions when language files, quests and guide books, hardcoded text, and the button, key and screens of Mangchi all work.

1. Screens: Copy the folder of the closest version in `ui/src` and name it after the new version. `GameScreen` is the full screen, `GameCorner` the button on the title screen, `GameDoor` the screen opened from the mod list. The other files contain only the signatures of the game classes that are called. They are used for compiling and are not included in the jar.
2. Names of game classes in the screens: The following commands print all calls that do not exist in this version. When nothing is printed, the name table in `ui/src/main/resources` is also complete.

   ```bash
   ./gradlew :ui:classes
   python3 ui/names.py 1.19.2
   ```

   From 26.1 the game uses the Mojang names and the table is empty. Versions before 1.14.4 have no Mojang names and use the MCP names (`MCP_NAMES` in `names.py`).
3. Game classes to transform: Write `hook/places/<version>.txt` and check it with `./gradlew :hook:places -Pgames=1.19.2`. Also check that the methods still behave as in the previous version.
4. Version lists: Add the version to `mod.games` in `gradle.properties`, to `data/text/games.txt` and to `Able.kt` (fonts, editing).
5. Running the game: Start the game with each loader and a few mods, check the four points above and attach screenshots to the pull request.

The translation lists for each version on moru.gg are prepared by the maintainers. Request a version in an issue.

## Pull Requests

- Open an issue before starting larger work.
- Pull requests go to the `main` branch and contain one change each.
- Run `./gradlew :hook:places` and `./gradlew build` before submitting. CI runs the same checks.
- Commit messages state the type and the change in one line, for example `fix: 1.12.2 글꼴 렌더링 수정` or `docs: 지원 버전 갱신`. English is also accepted.
- The review covers whether the change does what it says, the modpack it was checked in, a test that fails without the change, and the effect on performance while the game runs.
- A pull request is merged after CI passes and one maintainer approves it. Minor corrections are made by the maintainers.

The following is not accepted.

- GPL, LGPL or AGPL code, including code rewritten sentence by sentence.
- Files, code or text of mods, modpacks or the game. Tests use examples written by hand.
- Mojang's lists of names. `names.py` stores them in `ui/build/names`, and they are not committed.
