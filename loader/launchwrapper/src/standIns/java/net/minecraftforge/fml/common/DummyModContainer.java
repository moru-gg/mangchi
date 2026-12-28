package net.minecraftforge.fml.common;

import com.google.common.eventbus.EventBus;
import java.io.File;

public class DummyModContainer implements ModContainer {
    public DummyModContainer(ModMetadata about) {}

    @Override
    public String getModId() {
        return null;
    }

    @Override
    public File getSource() {
        return null;
    }

    public boolean registerBus(EventBus bus, LoadController controller) {
        return false;
    }

    public String getGuiClassName() {
        return null;
    }
}
