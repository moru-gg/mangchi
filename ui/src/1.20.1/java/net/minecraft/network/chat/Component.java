package net.minecraft.network.chat;

public interface Component {
    static MutableComponent empty() {
        return null;
    }

    static MutableComponent literal(String text) {
        return null;
    }
}
