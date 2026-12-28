package org.lwjgl.sdl;

public class SDLEvents {
    public static native void SDL_SetEventFilter(SDL_EventFilterI filter, long passed);
}
