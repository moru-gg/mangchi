package gg.moru.mangchi.v1_16;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinWorkerThread;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

final class AwakeTest {
    @Test
    void onlyWhereJavaForgets() {
        assertTrue(Awake.forgets("1.8.0_51"));
        assertTrue(Awake.forgets("1.8.0_45-internal"));
        assertFalse(Awake.forgets("1.8.0_31"));
        assertFalse(Awake.forgets("1.8.0_60"));
        assertFalse(Awake.forgets("1.8.0_402-b06"));
        assertFalse(Awake.forgets("1.8.0_internal"));
        assertFalse(Awake.forgets("1.8.0"));
        assertFalse(Awake.forgets("17.0.15"));
    }

    @Test
    void wakesTheGamesPoolUntilThatIsShutDown() throws Exception {
        CountDownLatch handed = new CountDownLatch(1);
        ForkJoinPool pool = new ForkJoinPool(1, of -> {
            ForkJoinWorkerThread thread = new ForkJoinWorkerThread(of) {};
            thread.setName("Worker-Main-1");
            return thread;
        }, null, true) {
            @Override
            public boolean hasQueuedSubmissions() {
                return true;
            }

            @Override
            public void execute(Runnable task) {
                super.execute(task);
                handed.countDown();
            }
        };
        pool.submit(() -> {}).get();
        Thread awake = new Thread(new Awake());
        awake.setDaemon(true);
        awake.start();
        assertTrue(handed.await(30, TimeUnit.SECONDS));
        pool.shutdown();
        awake.join(30_000);
        assertFalse(awake.isAlive());
    }
}
