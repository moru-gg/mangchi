package net.minecraft.client.input;

public interface InputWithModifiers {
    default boolean hasControlDownWithQuirk() {
        return false;
    }

    default boolean hasShiftDown() {
        return false;
    }

    default boolean hasAltDown() {
        return false;
    }
}
