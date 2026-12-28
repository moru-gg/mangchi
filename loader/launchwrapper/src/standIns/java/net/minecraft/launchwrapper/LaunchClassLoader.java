package net.minecraft.launchwrapper;

import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.List;

public class LaunchClassLoader extends URLClassLoader {
    private List<IClassTransformer> transformers = new ArrayList<>();

    public LaunchClassLoader(URL[] sources) {
        super(sources, null);
    }

    public List<IClassTransformer> getTransformers() {
        return transformers;
    }
}
