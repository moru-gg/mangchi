package gg.moru.mangchi.screen;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.text.GameLanguage;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class PressTest {
    /** What the game does between two frames. */
    private final BlockingQueue<Runnable> next = new LinkedBlockingQueue<>();

    @Test
    void isShortAlsoWhenAFrameTakesLongerThanIt() throws InterruptedException {
        GameLanguage.running((Executor) next::add);
        Press press = new Press(false, StandIn.LOG);
        assertNotNull(next.poll(10, TimeUnit.SECONDS));
        // The game is still at its frame, and hears only now that the key is up.
        assertTrue(press.end());
    }

    @Test
    void isLongOnceItHasShownSomething() throws InterruptedException {
        GameLanguage.running((Executor) next::add);
        Press press = new Press(false, StandIn.LOG);
        while (!press.isShown) {
            // Other tests may want something of the game too.
            next.poll(10, TimeUnit.SECONDS).run();
        }
        assertFalse(press.end());
    }
}
