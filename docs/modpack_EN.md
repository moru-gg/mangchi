# Modpack Settings

[한국어](modpack.md) | **English**

Mangchi may be included in any modpack. `mangchi/settings.json` contains only the options to change. The other files in the `mangchi` folder must not be included.

```json
{
  "format": 1,
  "key": "F7",
  "off": ["button", "notices"],
  "on": ["logos"],
  "names": "beside",
  "chosen": {
    "ko_kr": { "modpack": "6b117fe1-cad0-49e2-ae48-1400850d0f23" }
  }
}
```

| Name | Value | If omitted |
|---|---|---|
| `key` | Key that opens the Mangchi screen. `F1` to `F25`. `""` for no key | First key from `F6` to `F10` that no other mod uses |
| `off` | Features to turn off | None |
| `on` | Features to turn on | None |
| `names` | English names. `"beside"`: next to item, block and mob names (`다이아몬드 (Diamond)`). `"below"`: below item names | Not shown |
| `chosen` | Translation to use for each language. Last part of its moru.gg address | Selected automatically |

## `off`

| Value | Feature |
|---|---|
| `moru` | All translations from moru.gg. Only the translations included in mods and the modpack are shown |
| `button` | Button on the title screen and in the pause menu |
| `updates` | Download of new translations |
| `code` | Translation of hardcoded text |
| `quests` | Translation of quests |
| `pictures` | Translation of all images |
| `guide-pictures` | Translation of images in quests and guide books |
| `menu-pictures` | Translation of images in menus |
| `texts` | Translation of text in modpack files of an unknown format |
| `search` | Search by English name and initial consonants |
| `typing` | Korean input |
| `notices` | Notifications |
| `mcjtylib_icons` | Fix for item icons in McJtyLib tooltips |
| `custommachinery_mods` | Fix for mod names in the block list of Custom Machinery |
| `mekanism_gauges` | Fix for clicks on Mekanism gauges in JEI |

## `on`

| Value | Feature |
|---|---|
| `logos` | Translation of logo images |
| `typing` | Korean input when the game language is not Korean |
| `translator` | Editing of translations ("Translator tools") |
