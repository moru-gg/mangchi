package org.lwjgl.sdl;

public abstract class SDL_EventFilter extends org.lwjgl.system.Callback implements SDL_EventFilterI {
    public static native SDL_EventFilter create(SDL_EventFilterI filter);
}
