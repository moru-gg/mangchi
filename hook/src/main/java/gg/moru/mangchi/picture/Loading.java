package gg.moru.mangchi.picture;

import gg.moru.mangchi.hook.Names;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

/** Has the game make one of its own textures again, so that it can take the place of the one in use. */
abstract class Loading {
    /** Each game has its own way to read a file on another thread than the one it draws on. */
    static Loading ofThisGame() {
        return Names.get("preloaded-texture") != null ? new Preloaded()
                : Names.get("simple-texture.read") != null ? new InTwoSteps() : new AtOnce();
    }

    /**
     * Begins to read a file, and gives what {@link #take} wants when that is done.
     *
     * @param files the game's own
     * @param beside runs what takes longer than a frame
     */
    abstract CompletableFuture<?> read(Object files, Object location, Executor beside) throws ReflectiveOperationException;

    /** Hands it to the graphics card, on the game's thread. @return the texture; null when the file can't be read */
    abstract Object take(Object files, Object read) throws ReflectiveOperationException;

    /** A texture without a file. */
    static Object ofImage(Object image) throws ReflectiveOperationException {
        for (Constructor<?> constructor : Names.type("dynamic-texture", image).getConstructors()) {
            Class<?>[] parameters = constructor.getParameterTypes();
            if (parameters.length == 1 && parameters[0].isInstance(image)) {
                return constructor.newInstance(image);
            }
            if (parameters.length == 2 && parameters[0] == Supplier.class && parameters[1].isInstance(image)) {
                return constructor.newInstance((Supplier<String>) () -> "mangchi", image);
            }
        }
        throw new NoSuchMethodException("the game has its textures in another way");
    }

    private static Object ofFile(String place, Object files, Object... arguments) throws ReflectiveOperationException {
        return Names.type(place, files).getConstructors()[0].newInstance(arguments);
    }

    /** AbstractTexture.load(ResourceManager), as it is called until 1.21.3. */
    private static Object load(Object texture, Object files) throws ReflectiveOperationException {
        for (Method method : texture.getClass().getMethods()) {
            Class<?>[] parameters = method.getParameterTypes();
            if (parameters.length == 1 && parameters[0].isInstance(files) && method.getReturnType() == void.class) {
                return call(method, texture, files) ? texture : null;
            }
        }
        throw new NoSuchMethodException("the game has its textures in another way");
    }

    /** @return false when the file can't be read */
    private static boolean call(Method method, Object texture, Object argument) throws ReflectiveOperationException {
        try {
            method.invoke(texture, argument);
            return true;
        } catch (InvocationTargetException unreadable) {
            return false;
        }
    }

    /** Until 1.21.3: PreloadedTexture, which the game has for its first screen. */
    private static final class Preloaded extends Loading {
        @Override
        CompletableFuture<?> read(Object files, Object location, Executor beside) throws ReflectiveOperationException {
            Object texture = ofFile("preloaded-texture", files, files, location, beside);
            for (Method method : texture.getClass().getMethods()) {
                if (method.getReturnType() == CompletableFuture.class && method.getParameterCount() == 0) {
                    return ((CompletableFuture<?>) method.invoke(texture)).thenApply(done -> texture);
                }
            }
            throw new NoSuchMethodException("the game reads its textures in another way");
        }

        @Override
        Object take(Object files, Object texture) throws ReflectiveOperationException {
            return load(texture, files);
        }
    }

    /** From 1.21.4 on every texture is read first, and then taken. */
    private static final class InTwoSteps extends Loading {
        @Override
        CompletableFuture<?> read(Object files, Object location, Executor beside) throws ReflectiveOperationException {
            Object made = ofFile("simple-texture", files, location);
            Method read = method(made, "simple-texture.read");
            CompletableFuture<Object[]> contents = new CompletableFuture<>();
            beside.execute(() -> {
                try {
                    contents.complete(new Object[] {made, read.invoke(made, files)});
                } catch (ReflectiveOperationException unreadable) {
                    contents.completeExceptionally(unreadable);
                }
            });
            return contents;
        }

        @Override
        Object take(Object files, Object read) throws ReflectiveOperationException {
            Object[] both = (Object[]) read;
            return call(method(both[0], "reloadable-texture.take"), both[0], both[1]) ? both[0] : null;
        }

        private static Method method(Object texture, String place) throws NoSuchMethodException {
            for (Method method : texture.getClass().getMethods()) {
                if (Names.is(place, method.getName()) && method.getParameterCount() == 1 && !method.isBridge()) {
                    return method;
                }
            }
            throw new NoSuchMethodException("the game has its textures in another way");
        }
    }

    /** Before 1.13 the game does both between two frames. */
    private static final class AtOnce extends Loading {
        @Override
        CompletableFuture<?> read(Object files, Object location, Executor beside) throws ReflectiveOperationException {
            return CompletableFuture.completedFuture(ofFile("old-texture", files, location));
        }

        @Override
        Object take(Object files, Object texture) throws ReflectiveOperationException {
            return load(texture, files);
        }
    }
}
