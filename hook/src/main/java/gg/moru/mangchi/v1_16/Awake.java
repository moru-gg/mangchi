package gg.moru.mangchi.v1_16;

import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinWorkerThread;
import java.util.concurrent.RejectedExecutionException;

/** 자바 8u40~8u59의 ForkJoinPool이 놓친 작업 깨우기 (JDK-8078490) */
final class Awake implements Runnable {
    static void keep() {
        if (forgets(System.getProperty("java.version"))) {
            Thread thread = new Thread(new Awake(), "mangchi awake");
            thread.setDaemon(true);
            thread.setPriority(Thread.MIN_PRIORITY);
            thread.start();
        }
    }

    /** @param java 예: 1.8.0_51 */
    static boolean forgets(String java) {
        return java.matches("1\\.8\\.0_[45]\\d(\\D.*)?");
    }

    @Override
    public void run() {
        ForkJoinPool pool = null;
        try {
            while (pool == null || !pool.isShutdown()) {
                Thread.sleep(50);
                if (pool == null) {
                    pool = find();
                } else if (pool.getActiveThreadCount() == 0 && pool.hasQueuedSubmissions()) {
                    pool.execute(() -> {});
                }
            }
        } catch (InterruptedException | RejectedExecutionException closed) {
            // 게임이 풀을 닫음
        }
    }

    /** 게임 클래스를 먼저 로드하지 않도록 스레드에서 찾음 */
    private static ForkJoinPool find() {
        Thread[] threads = new Thread[Thread.activeCount() * 2];
        int count = Thread.enumerate(threads);
        for (int i = 0; i < count; i++) {
            if (threads[i] instanceof ForkJoinWorkerThread && threads[i].getName().startsWith("Worker-Main-")) {
                return ((ForkJoinWorkerThread) threads[i]).getPool();
            }
        }
        return null;
    }
}
