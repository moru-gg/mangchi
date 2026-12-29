package gg.moru.mangchi.ui

import gg.moru.mangchi.core.Checks
import gg.moru.mangchi.core.Credit
import gg.moru.mangchi.core.Fault
import gg.moru.mangchi.core.NameStyle
import gg.moru.mangchi.core.Purpose
import gg.moru.mangchi.core.Switch
import gg.moru.mangchi.core.Supply
import gg.moru.mangchi.core.Piece
import gg.moru.mangchi.core.PieceKind
import gg.moru.mangchi.core.TextKind
import java.text.NumberFormat

/** Everything the screens say, in one language. */
internal interface Words {
    /** What we are called. */
    val us: String

    /** On the button in a corner of the title screen. */
    val corner: String
    val cornerOff: String
    val moruOff: String
    val modsOnly: String
    val enableMoru: String

    // Around every page.
    val home: String
    val keys: String
    val arrows: String

    // The first page.
    val settings: String

    /** What the percentage is a share of. */
    val ofAll: String
    val counting: String
    val left: String
    fun lines(count: Int): String
    val pictures: String
    fun pictures(count: Int): String
    val notCounted: String
    fun purpose(purpose: Purpose): String
    fun version(name: String): String
    val choose: String
    fun modsAndChosen(mods: Int, chosen: Int): String
    val works: String
    val worksUnknown: String
    fun worksFor(percent: Int): String
    val fails: String
    val failsHow: String
    val news: String
    fun newsOf(who: String?, mods: Int): String
    val take: String
    val taking: String
    val notTaken: String
    val taken: String
    val gameIsEnglish: String
    val language: String
    val loading: String

    // Whose they are.
    val anyMods: String
    val byHand: String
    val byMachine: String
    val nobody: String

    // Choosing.
    val changing: String
    val notReceived: String
    val offline: String
    val atOnce: String
    val booksLater: String
    val allAutomatic: String
    val automatic: String
    fun find(mods: Int): String
    fun all(count: Int): String
    fun inEnglish(count: Int): String
    fun chosen(count: Int): String
    val nothingFound: String
    val nothingInEnglish: String
    val nothingChosen: String
    val isChosen: String
    val isAutomatic: String
    val modpack: String
    val ownWords: String
    val columnWho: String
    val columnWorks: String
    val columnStars: String
    val columnVersion: String
    val columnLines: String
    fun options(count: Int): String
    val gone: String
    val nothingYet: String
    val inUse: String
    fun people(count: Int): String
    fun ratings(count: Int): String
    val receiving: String
    val sameTexts: String
    val noChange: String
    fun changes(count: Int): String
    val now: String
    val then: String
    val original: String
    val nobodys: String
    val use: String

    // Saying how it is.
    val whenPressed: String
    val whenOnline: String
    fun saying(what: String, who: String, works: Boolean, faults: List<Fault>): String
    fun alongWith(game: String, loader: String, version: String): String
    fun more(isOpen: Boolean): String
    fun fault(fault: Fault): String
    val send: String
    val cancel: String
    val close: String
    fun sent(state: Checks.State): String

    // The settings.
    val translating: String
    fun switch(switch: Switch): String
    fun about(switch: Switch): String?
    val names: String
    val showNames: String

    fun names(style: NameStyle): String

    /** Whose names are shown so. */
    fun named(style: NameStyle): String

    /** A name, and the English one. */
    val example: Pair<String, String>

    /** What has to do with writing: the key between Korean and English, and the two that always do it. */
    val typing: String
    val typingKey: String
    val typingKeys: String
    val rightControl: String
    val key: String
    val keyDoes: String
    fun keyAlso(what: String): String
    val turned: String
    val changeKey: String
    val pressKey: String

    // Fonts and texts changed by hand.
    val font: String
    val computerFonts: String
    val minecraftFont: String
    val findFont: String
    val noFonts: String
    val missingFont: String
    val missingLetters: String
    val preview: String
    val fontSize: String
    val fontLift: String
    val fontWeight: String
    fun weight(weight: FontWeight): String
    val resetAll: String
    val editMode: String
    val editKey: String
    val endMode: String
    val nextText: String
    val leaveMode: String
    val closeCard: String
    fun otherText(index: Int, count: Int): String
    val open: String
    val savedTimes: String
    val textList: String
    val saves: String
    val editText: String
    val currentText: String
    val newText: String
    val hereOnly: String
    fun everywhere(count: Int): String
    val saveText: String
    val saveNext: String
    val previous: String
    val undo: String
    val savedDraft: String
    val noTexts: String
    val findText: String
    val find: String
    val allTexts: String
    val untranslated: String
    val mine: String
    val chooseText: String
    val noMatches: String
    val doneTexts: String
    val failedRead: String
    val failedApply: String
    val retry: String
    val save: String
    val load: String
    val forget: String
    val exportFile: String
    val importFile: String
    val noSaves: String
    val noFiles: String
    val loadChanges: String
    val saved: String
    val loaded: String
    val exported: String
    val failedFile: String
    val fileFolder: String
    val staleSource: String
    val tokenError: String
    val tokenMissing: String
    val tokenExtra: String
    fun changedTexts(count: Int): String
    fun remaining(count: Int): String
    fun kind(kind: TextKind): String
    fun piece(piece: Piece): String

    // The notices.
    val good: String
    val later: String

    companion object {
        /** @param language the game's code of it; null while that is not known */
        fun of(language: String?): Words = if (language == "ko_kr") Korean else English

        fun number(value: Int): String = NumberFormat.getIntegerInstance().format(value)
    }
}

internal fun Words.kind(credit: Credit) = if (credit.kind == "hand") byHand else byMachine

internal fun Words.author(credit: Credit) = credit.author ?: nobody

internal fun Words.modName(supply: Supply, mod: String) = if (mod.isEmpty()) modpack else supply.overview?.nameOf(mod) ?: mod

private fun number(value: Int) = Words.number(value)

private object Korean : Words {
    override val us = "망치"
    override val corner = "번역 설정"
    override val cornerOff = "번역 꺼짐"
    override val moruOff = "모루 번역 꺼짐"
    override val modsOnly = "모드에 포함된 한국어만 표시"
    override val enableMoru = "켜기"

    override val home = "처음"
    override val keys = "짧게 열기 · 길게 원문"
    override val arrows = "이동"

    override val settings = "설정"
    override val ofAll = "이 팩의 글 가운데 한국어"
    override val counting = "세는 중"
    override val left = "번역이 아직 없는 글"
    override fun lines(count: Int) = "${number(count)}줄"
    override val pictures = "번역한 그림"
    override fun pictures(count: Int) = "${number(count)}장"
    override val notCounted = "세지 못한 글"

    override fun purpose(purpose: Purpose) = when (purpose) {
        Purpose.LANGUAGE -> "모드"
        Purpose.CODE -> "코드 속 글자"
        Purpose.QUESTS -> "퀘스트"
        Purpose.BOOKS -> "안내서"
        Purpose.MENUS -> "메뉴"
        Purpose.DATA -> "데이터팩"
        Purpose.SCRIPTS -> "스크립트"
    }

    override fun version(name: String) = "버전 $name"
    override val choose = "번역 고르기"
    override fun modsAndChosen(mods: Int, chosen: Int) = "모드 ${number(mods)}" + if (chosen > 0) " · 직접 ${number(chosen)}" else ""
    override val works = "잘 돼요"
    override val worksUnknown = "게임에서 확인"
    override fun worksFor(percent: Int) = "작동 $percent%"
    override val fails = "문제 있어요"
    override val failsHow = "안 바뀜 · 오역"
    override val news = "새 번역 있어요"
    override fun newsOf(who: String?, mods: Int) = listOfNotNull(who, if (mods > 0) "모드 ${number(mods)}개" else null).joinToString(" · ")
    override val take = "지금 적용"
    override val taking = "받는 중"
    override val notTaken = "받지 못했어요"
    override val taken = "새 번역 적용 중"
    override val gameIsEnglish = "게임 언어가 영어예요"
    override val language = "언어 바꾸기"
    override val loading = "불러오는 중"

    override val anyMods = "이 게임의 모드"
    override val byHand = "손번역"
    override val byMachine = "AI"
    override val nobody = "익명"

    override val changing = "바꾸는 중"
    override val notReceived = "받지 못해서 그대로예요"
    override val offline = "moru.gg에 연결되지 않아요"
    override val atOnce = "고르면 끄지 않고 바로 바뀌어요"
    override val booksLater = "책은 게임을 다시 켜면 바뀌어요"
    override val allAutomatic = "모두 자동으로"
    override val automatic = "자동으로"
    override fun find(mods: Int) = "모드 ${number(mods)}개 찾기"
    override fun all(count: Int) = "전체 ${number(count)}"
    override fun inEnglish(count: Int) = "영어가 남은 것 ${number(count)}"
    override fun chosen(count: Int) = "내가 고른 것 ${number(count)}"
    override val nothingFound = "찾는 모드가 없어요"
    override val nothingInEnglish = "영어가 남은 모드가 없어요"
    override val nothingChosen = "직접 고른 모드가 없어요"
    override val isChosen = "직접"
    override val isAutomatic = "자동"
    override val modpack = "모드팩"
    override val ownWords = "모드에 든 번역"
    override val columnWho = "올린 사람"
    override val columnWorks = "작동"
    override val columnStars = "별점"
    override val columnVersion = "버전"
    override val columnLines = "줄 · 날짜"
    override fun options(count: Int) = "후보 ${number(count)}개"
    override val gone = "고른 번역이 사라졌어요"
    override val nothingYet = "아직 번역이 없어요"
    override val inUse = "적용 중"
    override fun people(count: Int) = "${number(count)}명"
    override fun ratings(count: Int) = "${number(count)}개"
    override val receiving = "받는 중"
    override val sameTexts = "지금 글"
    override val noChange = "바뀌는 글 없음"
    override fun changes(count: Int) = "바뀌는 글 ${number(count)}"
    override val now = "지금"
    override val then = "바뀜"
    override val original = "원문"
    override val nobodys = "영어"
    override val use = "바로 적용"

    override val whenPressed = "보내기 누를 때만 한 번 보내요"
    override val whenOnline = "오프라인이면 연결될 때 보내요"

    override fun saying(what: String, who: String, works: Boolean, faults: List<Fault>): String {
        val about = "$what 번역($who)"
        if (works) return "${about}이 잘 돼요"
        if (faults.isEmpty()) return "${about}에 문제가 있어요"
        if (faults.size == 1) return about + when (faults[0]) {
            Fault.UNCHANGED -> "이 안 바뀌어요"
            Fault.MEANING -> "의 뜻이 틀려요"
            Fault.LETTERS -> "의 글자가 깨져요"
            Fault.CRASH -> " 때문에 게임이 꺼져요"
        }
        val all = faults.mapIndexed { i, fault ->
            val isLast = i == faults.size - 1
            when (fault) {
                Fault.UNCHANGED -> if (isLast) "안 바뀌어요" else "안 바뀌고"
                Fault.MEANING -> if (isLast) "뜻이 틀려요" else "뜻이 틀리고"
                Fault.LETTERS -> if (isLast) "글자가 깨져요" else "글자가 깨지고"
                Fault.CRASH -> if (isLast) "게임이 꺼져요" else "게임이 꺼지고"
            }
        }
        return "${about}에 문제가 있어요 (${all.joinToString(", ")})"
    }

    override fun alongWith(game: String, loader: String, version: String) =
        "함께 보내는 것: 마인크래프트 $game, $loader, $us $version. 깔린 모드 목록은 보내지 않아요"

    override fun more(isOpen: Boolean) = if (isOpen) "▼ 자세히 숨기기" else "▶ 자세히"

    override fun fault(fault: Fault) = when (fault) {
        Fault.UNCHANGED -> "안 바뀜"
        Fault.MEANING -> "뜻이 틀림"
        Fault.LETTERS -> "글자가 깨짐"
        Fault.CRASH -> "게임이 꺼짐"
    }

    override val send = "보내기"
    override val cancel = "취소"
    override val close = "닫기"

    override fun sent(state: Checks.State) = when (state) {
        Checks.State.SENT -> "보냈어요"
        Checks.State.WAITING -> "연결되면 보내요"
        Checks.State.REFUSED -> "보내지 못했어요"
        else -> "보내는 중"
    }

    override fun switch(switch: Switch) = when (switch) {
        Switch.MORU -> "모루 번역"
        Switch.UPDATES -> "새 번역 자동으로 받기"
        Switch.CODE -> "모드 코드 속 글자도 번역"
        Switch.QUESTS -> "퀘스트 번역"
        Switch.PICTURES -> "그림 번역"
        Switch.GUIDE_PICTURES -> "퀘스트 · 안내서"
        Switch.MENU_PICTURES -> "메뉴"
        Switch.LOGOS -> "로고"
        Switch.SEARCH -> "영어와 초성으로도 찾기"
        Switch.TYPING -> "한글 입력"
        Switch.NOTICES -> "알림"
        Switch.TRANSLATOR -> "번역가 기능"
    }

    override val translating = "번역"
    override fun about(switch: Switch) = when (switch) {
        Switch.MORU -> "끄면 모드에 포함된 한국어만 표시"
        Switch.SEARCH -> "diamond, ㄷㅇㅇㅁㄷ → 다이아몬드"
        Switch.TYPING -> "한글이 조합되는 대로 보여요"
        else -> null
    }

    override val names = "이름"
    override val showNames = "이름 보기"
    override val example = "다이아몬드" to "Diamond"

    override fun names(style: NameStyle) = when (style) {
        NameStyle.ALONE -> "한국어"
        NameStyle.BESIDE -> "한국어 (English)"
        NameStyle.BELOW -> "English 아래에"
    }

    override fun named(style: NameStyle) = if (style == NameStyle.BELOW) "아이템" else "아이템 · 블록 · 몹 · 효과 · 마법 부여 · 생물 군계"

    override val typing = "입력"
    override val typingKey = "한/영 키"
    override val typingKeys = "한/영 · 오른쪽 Alt"
    override val rightControl = "오른쪽 Ctrl"
    override val key = "단축키"
    override val keyDoes = "짧게 누르면 열기 · 누르고 있는 동안 원문"
    override fun keyAlso(what: String) = "겹침: $what"
    override val changeKey = "바꾸기"
    override val pressKey = "키를 누르세요"
    override val turned = "바꾸면 바로 적용돼요"

    override val font = "글꼴"
    override val computerFonts = "컴퓨터의 글꼴"
    override val minecraftFont = "마인크래프트 글꼴"
    override val findFont = "글꼴 이름으로 찾기"
    override val noFonts = "찾은 글꼴 없음"
    override val missingFont = "고른 글꼴이 없어요"
    override val missingLetters = "한글 없음"
    override val preview = "게임 미리 보기"
    override val fontSize = "크기"
    override val fontLift = "위아래 자리"
    override val fontWeight = "두께"
    override fun weight(weight: FontWeight) = when (weight) {
        FontWeight.LIGHT -> "얇게"
        FontWeight.REGULAR -> "보통"
        FontWeight.BOLD -> "굵게"
    }
    override val resetAll = "모두 되돌리기"
    override val editMode = "수정 모드"
    override val editKey = "수정 모드 키"
    override val endMode = "끄기"
    override val nextText = "다음 글"
    override val leaveMode = "나가기"
    override val closeCard = "카드 닫기"
    override fun otherText(index: Int, count: Int) = "다른 글 $index/$count"
    override val open = "열기"
    override val savedTimes = "저장한 때"
    override val textList = "번역 목록"
    override val saves = "저장 · 불러오기"
    override val editText = "번역 고치기"
    override val currentText = "지금 번역"
    override val newText = "고칠 번역"
    override val hereOnly = "여기만"
    override fun everywhere(count: Int) = "모두 ${number(count)}곳"
    override val saveText = "Enter 저장"
    override val saveNext = "저장하고 다음"
    override val previous = "이전"
    override val undo = "되돌리기"
    override val savedDraft = "쓰던 글"
    override val noTexts = "고칠 글 없음"
    override val findText = "원문 · 번역으로 찾기"
    override val find = "찾기"
    override val allTexts = "모두"
    override val untranslated = "안 된 것"
    override val mine = "내가 고친 것"
    override val chooseText = "고칠 글 선택"
    override val noMatches = "찾은 글 없음"
    override val doneTexts = "모두 번역했어요"
    override val failedRead = "읽지 못했어요"
    override val failedApply = "바꾸지 못했어요"
    override val retry = "다시 읽기"
    override val save = "저장"
    override val load = "불러오기"
    override val forget = "삭제"
    override val exportFile = "파일로 내보내기"
    override val importFile = "파일 가져오기"
    override val noSaves = "저장한 때 없음"
    override val noFiles = "가져올 파일 없음"
    override val loadChanges = "불러오면 바뀔 글"
    override val saved = "저장했어요"
    override val loaded = "불러왔어요"
    override val exported = "파일로 내보냈어요"
    override val failedFile = "파일을 읽거나 쓰지 못했어요"
    override val fileFolder = "파일 폴더"
    override val staleSource = "원문이 바뀐 글"
    override val tokenError = "조각이 맞지 않아요"
    override val tokenMissing = "빠진 조각"
    override val tokenExtra = "더 있는 조각"
    override fun changedTexts(count: Int) = "고친 글 ${number(count)}"
    override fun remaining(count: Int) = "남은 글 ${number(count)}"
    override fun kind(kind: TextKind) = when (kind) {
        TextKind.ITEM -> "아이템"
        TextKind.BLOCK -> "블록"
        TextKind.TOOLTIP -> "설명"
        TextKind.SCREEN -> "메뉴"
        TextKind.QUEST -> "퀘스트"
        TextKind.BOOK -> "안내서"
        TextKind.CODE -> "코드 속 글"
        TextKind.OTHER -> "글"
    }
    override fun piece(piece: Piece) = when (piece.kind) {
        PieceKind.VALUE -> "값 ${piece.number}"
        PieceKind.NUMBER -> "숫자 ${piece.number}"
        PieceKind.COLOR -> "색"
        PieceKind.STYLE -> "모양"
        PieceKind.END -> "색 끝"
        PieceKind.BREAK -> "줄 바꿈"
        PieceKind.ITEM -> "아이템 이름"
        PieceKind.LINK -> "링크"
        PieceKind.KEY -> "버튼 이름"
        PieceKind.PLAYER -> "플레이어 이름"
        else -> piece.text
    }

    override val good = "이 번역 잘 되나요?"
    override val later = "나중에"
}

private object English : Words {
    override val us = "Mangchi"
    override val corner = "Translations"
    override val cornerOff = "Translations off"
    override val moruOff = "moru translations off"
    override val modsOnly = "Mod-provided translations only"
    override val enableMoru = "Enable"

    override val home = "Home"
    override val keys = "Tap to open · hold for English"
    override val arrows = "Move"

    override val settings = "Settings"
    override val ofAll = "of this pack's text is translated"
    override val counting = "Counting"
    override val left = "Not translated yet"
    override fun lines(count: Int) = if (count == 1) "1 line" else "${number(count)} lines"
    override val pictures = "Pictures translated"
    override fun pictures(count: Int) = number(count)
    override val notCounted = "Not counted"

    override fun purpose(purpose: Purpose) = when (purpose) {
        Purpose.LANGUAGE -> "mods"
        Purpose.CODE -> "text in code"
        Purpose.QUESTS -> "quests"
        Purpose.BOOKS -> "guide books"
        Purpose.MENUS -> "menus"
        Purpose.DATA -> "data packs"
        Purpose.SCRIPTS -> "scripts"
    }

    override fun version(name: String) = "Version $name"
    override val choose = "Translations"
    override fun modsAndChosen(mods: Int, chosen: Int) = counted(mods) + if (chosen > 0) " · ${number(chosen)} chosen" else ""
    override val works = "Works well"
    override val worksUnknown = "Seen in the game"
    override fun worksFor(percent: Int) = "Works for $percent%"
    override val fails = "Problem"
    override val failsHow = "Unchanged · wrong"
    override val news = "New translation"
    override fun newsOf(who: String?, mods: Int) = listOfNotNull(who, if (mods > 0) counted(mods) else null).joinToString(" · ")
    override val take = "Use it now"
    override val taking = "Receiving"
    override val notTaken = "Not received"
    override val taken = "The new translation is in use"
    override val gameIsEnglish = "The game is in English"
    override val language = "Change language"
    override val loading = "Loading"

    override val anyMods = "The mods of this game"
    override val byHand = "By hand"
    override val byMachine = "AI"
    override val nobody = "Anonymous"

    override val changing = "Changing"
    override val notReceived = "Not received, so nothing has changed"
    override val offline = "No connection to moru.gg"
    override val atOnce = "Changes at once, without a restart"
    override val booksLater = "Books change after a restart"
    override val allAutomatic = "All automatic"
    override val automatic = "Automatic"
    override fun find(mods: Int) = "Find in ${counted(mods)}"
    override fun all(count: Int) = "All ${number(count)}"
    override fun inEnglish(count: Int) = "In English ${number(count)}"
    override fun chosen(count: Int) = "Chosen ${number(count)}"
    override val nothingFound = "No such mod"
    override val nothingInEnglish = "No mod is left in English"
    override val nothingChosen = "Nothing is chosen by hand"
    override val isChosen = "Chosen"
    override val isAutomatic = "Auto"
    override val modpack = "Modpack"
    override val ownWords = "The mod's own"
    override val columnWho = "Uploaded by"
    override val columnWorks = "Works"
    override val columnStars = "Rating"
    override val columnVersion = "Version"
    override val columnLines = "Lines · date"
    override fun options(count: Int) = if (count == 1) "1 translation" else "${number(count)} translations"
    override val gone = "the chosen one is gone"
    override val nothingYet = "No translation yet"
    override val inUse = "In use"
    override fun people(count: Int) = if (count == 1) "1 person" else "${number(count)} people"
    override fun ratings(count: Int) = if (count == 1) "1 rating" else "${number(count)} ratings"
    override val receiving = "Receiving"
    override val sameTexts = "Texts in use"
    override val noChange = "Nothing changes"
    override fun changes(count: Int) = if (count == 1) "1 text changes" else "${number(count)} texts change"
    override val now = "Now"
    override val then = "Then"
    override val original = "English"
    override val nobodys = "English"
    override val use = "Use it"

    override val whenPressed = "Sent once, when you press Send"
    override val whenOnline = "Sent later if there is no connection"

    override fun saying(what: String, who: String, works: Boolean, faults: List<Fault>): String {
        val about = "The translation of $what ($who)"
        if (works) return "$about works well"
        if (faults.isEmpty()) return "$about has a problem"
        return "$about: " + faults.joinToString(", ") { fault ->
            when (fault) {
                Fault.UNCHANGED -> "texts do not change"
                Fault.MEANING -> "the meaning is wrong"
                Fault.LETTERS -> "letters are broken"
                Fault.CRASH -> "the game crashes"
            }
        }
    }

    override fun alongWith(game: String, loader: String, version: String) =
        "Also sent: Minecraft $game, $loader, $us $version. The list of your mods is not sent"

    override fun more(isOpen: Boolean) = if (isOpen) "▼ Less" else "▶ Details"

    override fun fault(fault: Fault) = when (fault) {
        Fault.UNCHANGED -> "Unchanged"
        Fault.MEANING -> "Wrong meaning"
        Fault.LETTERS -> "Broken letters"
        Fault.CRASH -> "Crashes"
    }

    override val send = "Send"
    override val cancel = "Cancel"
    override val close = "Close"

    override fun sent(state: Checks.State) = when (state) {
        Checks.State.SENT -> "Sent"
        Checks.State.WAITING -> "Sent when there is a connection"
        Checks.State.REFUSED -> "Could not be sent"
        else -> "Sending"
    }

    override fun switch(switch: Switch) = when (switch) {
        Switch.MORU -> "moru translations"
        Switch.UPDATES -> "Get new translations automatically"
        Switch.CODE -> "Translate texts in the code of mods"
        Switch.QUESTS -> "Translate quests"
        Switch.PICTURES -> "Translate pictures"
        Switch.GUIDE_PICTURES -> "Quests and guides"
        Switch.MENU_PICTURES -> "Menus"
        Switch.LOGOS -> "Logos"
        Switch.SEARCH -> "Find things by their English names too"
        Switch.TYPING -> "Type Korean"
        Switch.TRANSLATOR -> "Translator tools"
        Switch.NOTICES -> "Notices"
    }

    override val translating = "Translation"
    override fun about(switch: Switch) = when (switch) {
        Switch.MORU -> "Off: mod-provided translations only"
        Switch.SEARCH -> "diamond → 다이아몬드"
        Switch.TYPING -> "Shows each syllable as you type it"
        else -> null
    }

    override val names = "Names"
    override val showNames = "Show names"
    override val example = "Diamant" to "Diamond"

    override fun names(style: NameStyle) = when (style) {
        NameStyle.ALONE -> "Translated"
        NameStyle.BESIDE -> "Translated (English)"
        NameStyle.BELOW -> "English below"
    }

    override fun named(style: NameStyle) = if (style == NameStyle.BELOW) "Items" else "Items · blocks · mobs · effects · enchantments · biomes"

    override val typing = "Typing"
    override val typingKey = "Korean/English key"
    override val typingKeys = "한/영 · right Alt"
    override val rightControl = "Right Ctrl"
    override val key = "Key"
    override val keyDoes = "Tap to open · hold to see the English"
    override fun keyAlso(what: String) = "Also for: $what"
    override val changeKey = "Change"
    override val pressKey = "Press a key"
    override val turned = "Changes at once"

    override val font = "Font"
    override val computerFonts = "Installed fonts"
    override val minecraftFont = "Minecraft font"
    override val findFont = "Find a font"
    override val noFonts = "No fonts found"
    override val missingFont = "Chosen font missing"
    override val missingLetters = "No Korean"
    override val preview = "Game preview"
    override val fontSize = "Size"
    override val fontLift = "Vertical position"
    override val fontWeight = "Weight"
    override fun weight(weight: FontWeight) = when (weight) {
        FontWeight.LIGHT -> "Light"
        FontWeight.REGULAR -> "Regular"
        FontWeight.BOLD -> "Bold"
    }
    override val resetAll = "Reset all"
    override val editMode = "Edit mode"
    override val editKey = "Edit mode key"
    override val endMode = "Exit mode"
    override val nextText = "Next text"
    override val leaveMode = "Exit"
    override val closeCard = "Close card"
    override fun otherText(index: Int, count: Int) = "Other text $index/$count"
    override val open = "Open"
    override val savedTimes = "Saved versions"
    override val textList = "Text list"
    override val saves = "Save · load"
    override val editText = "Edit translation"
    override val currentText = "Current translation"
    override val newText = "Your translation"
    override val hereOnly = "This text"
    override fun everywhere(count: Int) = "All ${number(count)} places"
    override val saveText = "Enter Save"
    override val saveNext = "Save and next"
    override val previous = "Previous"
    override val undo = "Undo"
    override val savedDraft = "Draft"
    override val noTexts = "No texts to edit"
    override val findText = "Find English or translation"
    override val find = "Find"
    override val allTexts = "All"
    override val untranslated = "Untranslated"
    override val mine = "Changed by me"
    override val chooseText = "Choose a text"
    override val noMatches = "No texts found"
    override val doneTexts = "All translated"
    override val failedRead = "Could not read"
    override val failedApply = "Could not apply"
    override val retry = "Read again"
    override val save = "Save"
    override val load = "Load"
    override val forget = "Delete"
    override val exportFile = "Export file"
    override val importFile = "Import file"
    override val noSaves = "No saved versions"
    override val noFiles = "No files to import"
    override val loadChanges = "Changes when loaded"
    override val saved = "Saved"
    override val loaded = "Loaded"
    override val exported = "Exported"
    override val failedFile = "Could not read or write file"
    override val fileFolder = "Files folder"
    override val staleSource = "English has changed"
    override val tokenError = "Tokens do not match"
    override val tokenMissing = "Missing tokens"
    override val tokenExtra = "Extra tokens"
    override fun changedTexts(count: Int) = "${number(count)} changed"
    override fun remaining(count: Int) = "${number(count)} left"
    override fun kind(kind: TextKind) = when (kind) {
        TextKind.ITEM -> "Item"
        TextKind.BLOCK -> "Block"
        TextKind.TOOLTIP -> "Tooltip"
        TextKind.SCREEN -> "Menu"
        TextKind.QUEST -> "Quest"
        TextKind.BOOK -> "Guide"
        TextKind.CODE -> "Text in code"
        TextKind.OTHER -> "Text"
    }
    override fun piece(piece: Piece) = when (piece.kind) {
        PieceKind.VALUE -> "Value ${piece.number}"
        PieceKind.NUMBER -> "Number ${piece.number}"
        PieceKind.COLOR -> "Colour"
        PieceKind.STYLE -> "Style"
        PieceKind.END -> "Colour end"
        PieceKind.BREAK -> "Line break"
        PieceKind.ITEM -> "Item name"
        PieceKind.LINK -> "Link"
        PieceKind.KEY -> "Key name"
        PieceKind.PLAYER -> "Player name"
        else -> piece.text
    }

    override val good = "Does this translation work well?"
    override val later = "Later"

    private fun counted(mods: Int) = if (mods == 1) "1 mod" else "${number(mods)} mods"
}
