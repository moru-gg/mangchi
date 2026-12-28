package gg.moru.mangchi.core

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.io.TempDir

/** Files as modpacks have them, and what somebody has written into the same ones in another language. */
class ModpackFilesTest {
    @TempDir
    lateinit var game: Path

    private fun byHash(path: String, vararg texts: Pair<String, String>) = ModpackFiles(game).byHash(mapOf(path to mapOf(*texts)))

    private fun hashes(vararg texts: Pair<String, String>) = texts.associate { (english, text) -> SourceHash.hex(english) to text }

    @Test
    fun `a menu is known by the ids of what is on it`() {
        game.put(
            "config/fancymenu/customization/Main Menu.txt",
            """
            type = fancymenu_layout

            layout-meta {
              identifier = title_screen
              custom_menu_title = Our Pack
            }

            element {
              [executable_action_instance:7e9e][action_type:openlink] = https://example.org
              element_type = custom_button
              label = Singleplayer
              description = Go in%n%and = play
              instance_identifier = one-1
            }
            vanilla_button {
              instance_identifier = 505280
              label = {"text":"Quit","color":"red"}
              slider_label = Volume
              inner {
                label = Not this
              }
            }
            element {
              source = Hello, %playername%!
              hoverlabel = 
              instance_identifier = text-2
            }
            element {
              source = nobody knows it
            }
            """.trimIndent().replace("\n", "\r\n"),
        )
        assertEquals(
            hashes(
                "Our Pack" to "우리 팩", "Singleplayer" to "싱글플레이", "Go in\nand = play" to "들어가서\n놀아요", "Quit" to "나가기", "Volume" to "소리",
                "Hello, %playername%!" to "%playername%님, 안녕하세요!",
            ),
            byHash(
                "config/fancymenu/customization/main menu.txt",
                "custom_menu_title" to "우리 팩", "one-1.label" to "싱글플레이", "one-1.description" to "들어가서%n%놀아요",
                "505280.slider_label" to "소리", "505280.label" to "{\"text\":\"나가기\",\"color\":\"blue\"}", "text-2.source" to "%playername%님, 안녕하세요!",
                "text-2.hoverlabel" to "비어 있던 곳",
                // Gone since, or with a link of its own.
                "gone-3.label" to "없어요", "one-1.hoverlabel" to "[여기](https://example.com)",
            ),
        )
        assertEquals(emptyMap(), byHash("config/fancymenu/customization/main menu.txt", "text-2.source" to "안녕하세요! ![](https://example.com/a.png)"))
        assertEquals(emptyMap(), byHash("config/fancymenu/customization/other.txt", "one-1.label" to "싱글플레이"))
    }

    @Test
    fun `lines of a file are told by their number while there are as many`() {
        game.put("config/fancymenu/assets/tips.txt", "Press *R* to roll.\n\nSleep at night.\n")
        assertEquals(
            hashes("Press *R* to roll." to "*R*로 굴러요.", "Sleep at night." to "밤에는 자요."),
            byHash("config/fancymenu/assets/tips.txt", "0/2" to "*R*로 굴러요.", "1/2" to "밤에는 자요."),
        )
        assertEquals(emptyMap(), byHash("config/fancymenu/assets/tips.txt", "0/3" to "처음", "1/3" to "밤에는 자요.", "2/3" to "끝"))
    }

    @Test
    fun `the lines on the title are found in the folders packs of the modpack are in`() {
        for (path in listOf("config/openloader/resources/ours/assets/minecraft/texts/splashes.txt", "kubejs/assets/minecraft/texts/splashes.txt")) {
            game.put(path, "Lost again!\r\nMind the kettle\r\n")
            assertEquals(hashes("Lost again!" to "또 길을 잃었어요!"), byHash(path, "0/2" to "또 길을 잃었어요!", "1/3" to "주전자를 조심하세요"))
        }
    }

    @Test
    fun `texts in JSON are found by the way to them`() {
        game.put("config/KeyFlow/pack-profile.json", "{\"displayNameOverrides\":{\"keyflow:key/gui.open_map\":\"Map\"},\"wheelQuickSlot\":0}")
        game.put("config/chatplus/chatplus-v2.7.0.json", "{\"chatWindows\":[{\"tabs\":[{\"name\":\"All\"},{\"name\":\"Loot\"}]}]}")
        game.put("datapacks/ours/data/ours/broken.json", "{\"name\":")
        assertEquals(hashes("Map" to "지도"), byHash("config/keyflow/pack-profile.json", "displayNameOverrides.keyflow:key/gui.open_map" to "지도"))
        assertEquals(
            hashes("Loot" to "전리품"),
            byHash("config/chatplus/chatplus-v2.7.0.json", "chatWindows.0/1.tabs.1/2.name" to "전리품", "chatWindows.0/1.tabs.0/3.name" to "전체", "chatWindows.0/1" to "창"),
        )
        assertEquals(emptyMap(), byHash("datapacks/ours/data/ours/broken.json", "name" to "이름"))
        game.put("config/firstjoinmessage.json5", "{\n\t// Leave \"it\" empty: {none}\n\t\"firstJoinMessage\": \"Press H!\",\n\t// min: 0\n\t\"colour\": 13\n}")
        assertEquals(hashes("Press H!" to "H를 눌러요!"), byHash("config/firstjoinmessage.json5", "firstJoinMessage" to "H를 눌러요!"))
    }

    @Test
    fun `a quest of Better Questing is found by its number, wherever it stands`() {
        val name = "properties:10.betterquesting:10.name:8"
        fun quest(number: Int, name: String) = "{ \"questID:3\": $number, \"properties:10\": { \"betterquesting:10\": { \"name:8\": \"$name\" } } }"
        game.put(
            "config/betterquesting/DefaultQuests.json",
            "{ \"questDatabase:9\": { \"0:10\": ${quest(4, "Stone Age")}, \"1:10\": ${quest(17, "Iron Age")} } }",
        )
        assertEquals(
            hashes("Iron Age" to "철기 시대", "Stone Age" to "석기 시대"),
            byHash("config/betterquesting/defaultquests.json", "questDatabase:9.#17.$name" to "철기 시대", "questDatabase:9.0:10.$name" to "석기 시대", "questDatabase:9.#1.$name" to "없음"),
        )
    }

    @Test
    fun `a line of a script is found by what stands around its texts`() {
        game.put(
            "kubejs/client_scripts/Tooltips.js",
            """
            // Don't look here: "Fuel"
            ItemEvents.tooltip(event => {
                event.add('pack:coal', Text.gray('It\'s \u0066uel'))  // for later
                event.add("pack:ore", [Text.red("Mine\nit"), Text.of("Rare")])
                event.add('pack:log', Text.gray('Wood'))
                tip("First"); tip("Second")
                say("Third")
                say("Fourth")
                tell("Once")
                tell(`Hello ${'$'}{name}`)
            })
            """.trimIndent(),
        )
        assertEquals(
            hashes("It's fuel" to "'연료'예요", "Mine\nit" to "캐\n세요", "First" to "첫째", "Fourth" to "넷째", "Third" to "셋째"),
            byHash(
                "kubejs/client_scripts/tooltips.js",
                "10/12" to "say(\"넷째\")", "9/12" to "say(\"셋째\")", "3/12" to "tip(\"첫째\"); tip(\"Second\")",
                "0/12" to "event.add('pack:coal', Text.gray('\\'연료\\'예요'))",
                "1/12" to "event.add(\"pack:ore\", [Text.red(\"캐\\n세요\"), Text.of(\"Rare\")])",
                // Another item, another call, more of them than here, and a value nobody knows.
                "2/12" to "event.add('pack:leaf', Text.gray('나무'))", "4/12" to "event.remove('pack:log', Text.gray('나무'))",
                "5/12" to "tell(\"한 번\")", "6/12" to "tell(\"두 번\")", "7/12" to "tell(`안녕하세요 ${'$'}{name}`)",
            ),
        )
    }

    @Test
    fun `in a script as long as this one a line is where it was`() {
        game.put("kubejs/client_scripts/tooltips.js", "add([\n  Text.of('One'),\n  Text.of('Two'),\n  Text.of('Three'),\n])\n")
        assertEquals(
            hashes("Two" to "둘"),
            byHash("kubejs/client_scripts/tooltips.js", "2/6" to "Text.of('둘'),", "3/6" to "Text.red('셋'),", "1/9" to "Text.of('하나'),"),
        )
    }

    @Test
    fun `no other file is read`() {
        game.put("config/secret.txt", "One")
        game.put("options.txt", "One")
        game.put("mangchi/lines.json", "{\"one\":\"One\"}")
        for (path in listOf("config/secret.txt", "config/fancymenu/assets/../../secret.txt", "options.txt", "/etc/hostname")) {
            assertEquals(emptyMap(), byHash(path, "0/1" to "하나"))
        }
        assertEquals(emptyMap(), byHash("mangchi/lines.json", "one" to "하나"))
        assertEquals(emptyMap(), byHash("config/../mangchi/lines.json", "one" to "하나"))
    }
}
