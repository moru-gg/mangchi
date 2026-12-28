package gg.moru.mangchi.text;

/** Made out of a text by a method of {@code String}, which does the same to the translation. */
final class Changed extends Origin {
    /** A method of {@code String}, with what it is called on in front. */
    interface Method {
        String on(String... texts);
    }

    private final Method method;
    private final String[] texts;

    private Changed(String string, int depth, Method method, String[] texts) {
        super(string, depth);
        this.method = method;
        this.texts = texts;
    }

    static String by(Method method, String... texts) {
        String string = method.on(texts);
        for (String text : texts) {
            if (string == text) {
                // Nothing to change in it: that is no new string, and perhaps a player's.
                return string;
            }
        }
        int depth = depthAbove((Object[]) texts);
        if (depth > 0 && depth <= DEEPEST && string.length() <= LONGEST && !string.isEmpty()) {
            new Changed(string, depth, method, texts);
        }
        return string;
    }

    @Override
    int proof() {
        return proof((Object[]) texts);
    }

    @Override
    boolean hasOwn(String translated) {
        return hasOwn((Object[]) texts);
    }

    @Override
    String translated(Language language, String string) {
        String[] shown = new String[texts.length];
        boolean isSame = true;
        for (int i = 0; i < texts.length; i++) {
            shown[i] = shown(language, texts[i]);
            isSame &= shown[i] == texts[i];
        }
        return isSame ? null : method.on(shown);
    }
}
