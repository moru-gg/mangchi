package net.minecraft.client.input;

public final class KeyEvent implements InputWithModifiers {
    private KeyEvent() {}

    public native int key();

    @Override
    public native boolean hasControlDownWithQuirk();

    @Override
    public native boolean hasShiftDown();

    @Override
    public native boolean hasAltDown();
}
