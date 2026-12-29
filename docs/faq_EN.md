# FAQ

[한국어](faq.md) | **English**

## Nothing is translated

- Set the game language to Korean. No translations have been published for other languages yet.
- The first start requires an internet connection. With a slow connection, translations are applied during the game or at the next start. Downloaded translations also work offline.
- If the title screen has no "Translations" button, check the [supported versions](../README_EN.md#supported-versions) and loaders.

## Some mods stay in English

No translation has been published, or the English text changed after it was translated. `F6` → "Translations" can list only the mods with English text left.

- Translations made with a moru app older than 3.0 are applied after they are published on moru.gg.
- New translations are checked at most once every 12 hours.
- Text that a mod or modpack stores in its own file format is only partly supported. Report where the text appears in an [issue](https://github.com/moru-gg/mangchi/issues).

## A translation is wrong

`F6` → "Translations" shows who published a translation and allows switching to another one. Books change after a restart. "Problem" followed by "Send" reports the translation.

Translations of hardcoded text are often not in this list. Open an [issue](https://github.com/moru-gg/mangchi/issues) with the mod name, the displayed text and the correct text.

## Editing a translation

1. Turn on "Translator tools" in the Mangchi settings. The option is not shown while the game language is English.
2. Press `F8` on any screen.
3. Select a text, edit it and press Enter.

Edits are kept after a restart and when new translations arrive. If a mod update changes the English text, the published translation is shown again and the edit stays in the list. Text in images and some guide books cannot be edited.

Edits are stored in `mangchi/edits` in the game folder, exported files in `mangchi/edits/files`. Files placed in `mangchi/edits/files` appear under "Import file".

## A font is not in the list

Fonts installed after the list was opened appear after a restart. Symbol fonts and fonts with only an italic style are not listed. Letters missing from the selected font and resource pack icons keep their original font.

## Is it compatible with Korean resource packs?

The resource pack takes priority. Mangchi translates the text that the resource pack does not contain. Korean translations included in a mod are also kept.

## Showing only the Korean that mods include

Turn off "moru translations" in the Mangchi settings. Only the Korean included in mods, modpacks and resource packs is shown, and the game language does not change. Edits are hidden as well and return when it is turned on again.

The books of Tinkers' Construct and Oracle Index change after a restart or `F3`+`T`. Chat messages that are already shown and names saved by map mods do not change.

## Does it run on unsupported versions?

Not sufficiently tested. Text may stay in English or be missing.

## The game language changed to Korean

If the computer language is Korean and the game language is English, the game is switched once at the first start. After that, the language selected in the game is kept.

## Percentage on the Mangchi screen

Share of all lines in the modpack that are displayed in Korean. Translations included in the mods are counted.

## 1.12.2: letters are small or blurred

If a font is selected in the Mangchi settings, text is displayed in that font.

## 1.12.2: some text stays in Korean while `F6` is held

Buttons and titles of a screen that was open before the key was pressed do not change to the original text.

## 1.16.5: Mangchi is not in the mod list

If the title screen has a "Translations" button, Mangchi is running.

## The earlier version still runs after an update

The jar of the earlier version is still in `mods`. Delete it and restart the game. The version in use is shown at the bottom of the first Mangchi screen.

- 1.12.2: the game does not start while both files are there.
- 1.21.1 NeoForge: a warning says that the new file is for Fabric.

## The game crashes

Check whether the game also crashes without Mangchi. If it only crashes with Mangchi, attach the newest file in `crash-reports` and `logs/latest.log` to an [issue](https://github.com/moru-gg/mangchi/issues).

## Privacy

- Reports: translation ID, whether it works and the type of problem, Minecraft version, loader, Mangchi version, time. moru.gg can see the IP address at that time.
- Download logs: moru can also see a sample in Cloudflare, but does not identify users.
- Computer fonts: searched only when the font settings are opened or a font is selected. Fonts are read in place and not copied.

## Uninstalling

1. Delete the Mangchi jar from `mods`.
2. Delete the `mangchi` folder in the game folder. To keep edited translations, copy `mangchi/edits` first.
3. On an English Windows with Korean letters in the path of the game folder, also delete `C:\ProgramData\mangchi`.

Files of other mods are not changed. The game keeps the last selected language.
