package gg.moru.mangchi.modpack;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.StandIn;
import java.util.Collections;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class JoinMessageRewriterTest {
    @AfterEach
    void nothingWentWrong() {
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "_common_fabric", "_common_forge"})
    void whoeverIsNewIsGreetedByName(String loader) {
        String mod = "com.natamus.firstjoinmessage" + loader;
        StandIn join = new StandIn(new JoinMessageRewriter(), mod + ".events", mod + ".config", "gg.moru.mangchi.text");
        join.add(mod + ".config.ConfigHandler", "public static String firstJoinMessage = \"Welcome, %s! Press H.\";"
                + "public static String serverBroadcastMessage = \"\"; public static int colour = 13;");
        join.add(mod + ".events.FirstSpawnEvent", "public static String say(String player) {"
                + "String said = ConfigHandler.colour + \"\"; if (!ConfigHandler.serverBroadcastMessage.isEmpty()) return said;"
                + "return ConfigHandler.firstJoinMessage.replace(\"%s\", player); }");
        StandIn.speak("Welcome, %s! Press H.", "%s님, 어서 와요! H를 눌러 보세요.");
        assertEquals("Steve님, 어서 와요! H를 눌러 보세요.", join.run("return Drawn.text(FirstSpawnEvent.say(\"Steve\"));"));
        assertEquals("Welcome, Steve! Press H.", join.run("return FirstSpawnEvent.say(\"Steve\");"));
    }
}
