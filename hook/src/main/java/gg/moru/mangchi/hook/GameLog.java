package gg.moru.mangchi.hook;

import gg.moru.mangchi.core.About;
import gg.moru.mangchi.core.Log;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Log4j, which the game itself logs with and every loader has ready. The official launcher's log does not say
 * who a line is from, so the lines do.
 */
public final class GameLog implements Log {
    private static final String OURS = "[" + About.ID + "] ";

    private final Logger logger = LogManager.getLogger(About.ID);

    @Override
    public void info(String message) {
        logger.info(OURS + message);
    }

    @Override
    public void warn(String message, Throwable cause) {
        logger.warn(OURS + message, cause);
    }
}
