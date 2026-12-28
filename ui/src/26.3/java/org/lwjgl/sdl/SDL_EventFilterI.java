package org.lwjgl.sdl;

public interface SDL_EventFilterI {
    boolean invoke(long passed, long event);
}
