package gg.moru.mangchi.scan

import gg.moru.mangchi.core.WordOrder
import java.nio.file.Files
import java.util.ServiceLoader
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import org.junit.jupiter.api.Assumptions.assumeTrue

/** With the library itself, where `natives.sh` has built the one for this computer. */
class NativeOrderTest {
    private val order = ServiceLoader.load(WordOrder::class.java).single()

    @BeforeTest
    fun isBuilt() {
        val name = Library.nameFor(System.getProperty("os.name"), System.getProperty("os.arch"))
        assumeTrue(Library::class.java.getResource("natives/$name") != null, "there is no $name")
        order.load(Files.createTempDirectory("order"))
    }

    @Test
    fun `values the wrong way round get numbers`() {
        assertEquals("📖 %2\$s쪽 중 %1\$s쪽", order.right("ko_kr", "📖 Page %s of %s", "📖 %s쪽 중 %s쪽"))
        assertEquals("%2\$s님이 %1\$d일 전에 물을 줌", order.right("ko_kr", "Last watered %d days ago by %s", "%s님이 %d일 전에 물을 줌"))
    }

    @Test
    fun `a right line comes back as it is`() {
        val line = "%s에서 %s(으)로 옮겼습니다"
        assertSame(line, order.right("ko_kr", "Moved from %s to %s", line))
    }

    @Test
    fun `there is no line where nobody can tell`() {
        assertNull(order.right("ko_kr", "%1\$d of %2\$d Lanterns", "%1\$d의 %2\$d 등불"))
    }
}
