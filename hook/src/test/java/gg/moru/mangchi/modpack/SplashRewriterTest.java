package gg.moru.mangchi.modpack;

import gg.moru.mangchi.hook.Names;
import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.StandIn;
import java.util.Collections;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SplashRewriterTest {
    @AfterEach
    void nothingWentWrong() {
        StandIn.likeMojang("1.20.1");
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    @ParameterizedTest
    @ValueSource(strings = {"net.minecraft.client.resources.SplashManager", "net.minecraft.class_4008"})
    void aLineOnTheTitleIsTheModpacks(String type) {
        Names.of("1.20.1", type.contains("class_") ? Names.FABRIC : Names.MOJANG);
        StandIn game = new StandIn(new SplashRewriter(), "java.io", "java.util.stream", "gg.moru.mangchi.text");
        game.add(type, "public static java.util.List<String> read(String file) {"
                + "return new BufferedReader(new StringReader(file)).lines().map(String::trim).filter(line -> !line.isEmpty()).collect(Collectors.toList()); }");
        StandIn.speak("Mind the kettle!", "주전자를 조심하세요!", "Lost again!", "또 길을 잃었어요!");
        assertEquals("[주전자를 조심하세요!, 또 길을 잃었어요!, Also try a nap!]", game.run(
                "return " + type + ".read(\"Mind the kettle! \\n\\nLost again!\\nAlso try a nap!\").stream().map(Drawn::text).collect(Collectors.toList());"));
    }
}
