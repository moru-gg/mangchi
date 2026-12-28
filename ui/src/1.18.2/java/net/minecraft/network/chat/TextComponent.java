package net.minecraft.network.chat;

public class TextComponent implements Component {
    public static final Component EMPTY = new TextComponent("");

    public TextComponent(String text) {}
}
