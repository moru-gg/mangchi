package org.lwjgl.sdl;

public class SDL_Event {
    public static native SDL_Event create(long address);

    public native int type();

    public native SDL_TextEditingEvent edit();

    public native SDL_MouseMotionEvent motion();

    public native SDL_MouseWheelEvent wheel();
}
