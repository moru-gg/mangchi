package gg.moru.mangchi.ui

import gg.moru.mangchi.core.Credit
import gg.moru.mangchi.core.Edits
import gg.moru.mangchi.core.Fonts
import gg.moru.mangchi.core.Game
import gg.moru.mangchi.core.GameTexts
import gg.moru.mangchi.core.Loader
import gg.moru.mangchi.core.Log
import gg.moru.mangchi.core.Supply
import gg.moru.mangchi.core.TextKind
import gg.moru.mangchi.core.TextRow
import gg.moru.mangchi.core.TextRows
import gg.moru.mangchi.core.Translator
import java.nio.file.Path
import java.nio.file.Files
import java.util.concurrent.CompletableFuture

internal class TranslatorFixture(root: Path) : java.io.Closeable {
    val folder: Path = root.resolve("game")
    private object Quiet : Log {
        override fun info(message: String) = Unit
        override fun warn(message: String, cause: Throwable) = Unit
    }
    val game = Game(Loader.FORGE, "1.20.1", folder, Quiet)
    val supply = Supply(game)
    private val folderClass = Class.forName("gg.moru.mangchi.core.Folder")
    private val storage = folderClass.constructors.single().newInstance(folder.resolve("mangchi"), Quiet)
    val edits = Edits::class.java.getConstructor(folderClass, String::class.java, Log::class.java).newInstance(storage, "ko_kr", Quiet)
    private val settingsClass = Class.forName("gg.moru.mangchi.core.Settings")
    private val settings = settingsClass.getConstructor(folderClass).newInstance(storage)
    private val fontFolder = Files.createDirectories(folder.resolve("fonts")).also {
        Files.write(it.resolve("regular.ttf"), Typefaces::class.java.getResourceAsStream("all-400.ttf")!!.use { stream -> stream.readBytes() })
    }
    val fonts = Fonts::class.java.constructors.first { it.parameterCount == 4 }
        .newInstance(settings, Quiet, listOf(fontFolder), { "ko_kr" }) as Fonts
    val credit = Credit::class.java.getConstructor(String::class.java, String::class.java, String::class.java, String::class.java)
        .newInstance("fixture", "Copper Workshop", "Birch", "hand")
    val entries = listOf(
        TextRow("item.workshop.linker", "Copper Workshop", TextKind.ITEM, "Furnace Settings Linker", "화로 설정 연결기", true, credit),
        TextRow("tooltip.workshop.copy", "Copper Workshop", TextKind.TOOLTIP, "Right click: copy settings", "오른쪽 클릭: 설정 복사", true, credit),
        TextRow("tooltip.workshop.paste", "Copper Workshop", TextKind.TOOLTIP, "Sneak-right click: paste settings", "웅크려 오른쪽 클릭: 설정 붙여넣기", true, credit),
        TextRow("tooltip.workshop.energy", "Copper Workshop", TextKind.TOOLTIP, "Consumes %s FE per tick", "매 틱 %s FE 소비", true, credit),
        TextRow("screen.workshop.heat", "Copper Workshop", TextKind.SCREEN, "Stored heat", "Stored heat", false, credit),
        TextRow("item.relic.cloak", "Forest Relics", TextKind.ITEM, "Leaf Cloak", "잎사귀 외투", true, credit),
        TextRow("quest.copper.first", "", TextKind.QUEST, "Your first steps", "첫걸음", true, null),
        TextRow("quest.copper.collect", "", TextKind.QUEST, "Collect %1\$s %2\$s", "%2\$s %1\$s개를 수집하세요", true, credit),
    )
    var result = CompletableFuture.completedFuture(TextRows(entries))
    var asked = emptyList<String>()
    val texts = object : GameTexts {
        override fun rows(): CompletableFuture<TextRows> = result.thenApply { it }
        override fun asked(isInTooltip: Boolean) = CompletableFuture.completedFuture(if (isInTooltip) asked.asReversed() else asked)
    }
    val translator = Translator::class.java.getConstructor(Edits::class.java, GameTexts::class.java).newInstance(edits, texts)

    init { supply.texts = texts }

    override fun close() {
        Edits::class.java.declaredMethods.first { it.name.startsWith("keep$") && it.parameterCount == 0 }
            .apply { isAccessible = true }.invoke(edits)
    }
}

internal fun gameFaces() = Typefaces.load().apply {
    get<CharArray>(regular, "glyphs").fill('\u0000')
    get<CharArray>(strong, "glyphs").fill('\u0000')
}

internal fun field(of: Any, name: String): java.lang.reflect.Field = of.javaClass.getDeclaredField(name).apply { isAccessible = true }

internal fun put(of: Any, name: String, value: Any?) { field(of, name).set(of, value) }

@Suppress("UNCHECKED_CAST")
internal fun <T> get(of: Any, name: String): T = field(of, name).get(of) as T
