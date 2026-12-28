package gg.moru.mangchi.scan;

import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Overview;
import gg.moru.mangchi.core.Supply;

/** A game that has started, and what the mod says of it. No site answers here. */
final class Counted {
    private static final long PATIENCE = 30_000;

    private Counted() {}

    static Overview of(Game game, String language) throws InterruptedException {
        Supply supply = new Supply(game, "http://127.0.0.1:1/", 1_000);
        supply.settle(language);
        supply.await();
        supply.gameIsUp();
        long end = System.nanoTime() + PATIENCE * 1_000_000;
        while (System.nanoTime() < end) {
            Overview overview = supply.getOverview();
            if (overview != null && overview.isWhole()) {
                return overview;
            }
            Thread.sleep(20);
        }
        throw new AssertionError("nobody has counted");
    }
}
