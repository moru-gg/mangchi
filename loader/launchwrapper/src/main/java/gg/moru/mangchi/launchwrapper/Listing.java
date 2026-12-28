package gg.moru.mangchi.launchwrapper;

import com.google.common.eventbus.EventBus;
import gg.moru.mangchi.core.About;
import gg.moru.mangchi.hook.GameLog;
import java.util.Collections;
import net.minecraftforge.fml.common.DummyModContainer;
import net.minecraftforge.fml.common.LoadController;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModMetadata;

/** Our line in the list of mods. Forge makes one of these when it looks for the mods. */
public final class Listing extends DummyModContainer {
    public Listing() {
        super(about());
    }

    private static ModMetadata about() {
        ModMetadata about = new ModMetadata();
        about.modId = About.ID;
        about.name = About.NAME;
        about.version = About.VERSION;
        about.url = About.HOME;
        about.authorList = Collections.singletonList("Kunho Park");
        about.logoFile = "/assets/" + About.ID + "/icon.png";
        about.description = "모드를 내 언어로. Mods in your language.";
        return about;
    }

    /**
     * Asked when all mods are found and none of their classes is loaded.
     *
     * @return true, or it would say there that we are switched off
     */
    @Override
    public boolean registerBus(EventBus bus, LoadController controller) {
        LaunchOrigins origins = LaunchWrapperEntry.origins;
        try {
            if (origins != null) {
                origins.found(Loader.instance().getModList());
            }
        } catch (Exception problem) {
            new GameLog().warn("some mods keep the texts in their code", problem);
        }
        return true;
    }

    @Override
    public String getGuiClassName() {
        return ListingButton.class.getName();
    }
}
