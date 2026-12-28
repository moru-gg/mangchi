package net.minecraftforge.forgespi.locating;

import java.util.List;

public interface IModLocator extends IModProvider {
    List<?> scanMods();
}
