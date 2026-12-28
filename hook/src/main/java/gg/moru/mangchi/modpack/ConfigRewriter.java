package gg.moru.mangchi.modpack;

import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.text.Drawn;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Finds where mods show a name that a modpack has written into their config or their files in a data pack. Their
 * own screens for the config ask for the same names at other places, and get what is written there.
 */
public final class ConfigRewriter implements ClassRewriter {
    /** Which class shows what comes out of which method, or is in which field. */
    private static final Map<String, String> SHOWN = new HashMap<>();
    /** The rewards and decrees of Bountiful. It saves the field, and asks for the name only to show it. */
    private static final List<String> NAMED = Arrays.asList(
            "io/ejekta/bountiful/bounty/BountyDataEntry", "io/ejekta/bountiful/components/BountyDataEntry",
            "io/ejekta/bountiful/data/Decree");

    static {
        // The wheel and the search of KeyFlow: displayNameOverrides in config/keyflow/pack-profile.json
        String keyflow = "io/github/hxtomi/keyflow/";
        SHOWN.put(keyflow + "index/ActionIndex", keyflow + "profile/ProfileManager.displayName");
        // The tabs over the chat of ChatPlus, and how wide they are: names in config/chatplus/chatplus-v….json
        String chatplus = "com/ebicep/chatplus/features/";
        String tab = chatplus + "chattabs/ChatTab";
        SHOWN.put(chatplus + "chatwindows/TabSettings", tab + ".getName");
        SHOWN.put(tab, tab + ".getName");
        // The groups in the item list of REI: customGroups in config/roughlyenoughitems/collapsible.json5
        String rei = "me/shedaniel/rei/impl/";
        String group = rei + "client/config/collapsible/CollapsibleConfigManager$CustomGroup.name";
        SHOWN.put(rei + "common/entry/type/collapsed/CollapsibleEntryRegistryImpl", group);
        SHOWN.put(rei + "client/gui/screen/collapsible/CollapsibleEntriesScreen", group);
    }

    @Override
    public boolean wants(String type, byte[] bytes) {
        return SHOWN.containsKey(type) || NAMED.contains(type);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (!wants(node.name, null)) {
            return false;
        }
        String shown = SHOWN.get(node.name);
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if (shown == null) {
                changed |= method.name.equals("getName") && Insert.returning(method, Drawn.class, "shown");
                continue;
            }
            for (AbstractInsnNode at : method.instructions.toArray()) {
                if (shown.equals(from(at))) {
                    method.instructions.insert(at, Insert.translate(Drawn.class, "shown"));
                    changed = true;
                }
            }
        }
        if (!changed) {
            throw new IllegalStateException(node.name + " shows its names in another way");
        }
        return true;
    }

    /** Where a string comes from, null for anything else. */
    private static String from(AbstractInsnNode at) {
        if (at instanceof MethodInsnNode && ((MethodInsnNode) at).desc.endsWith(")" + Insert.STRING)) {
            return ((MethodInsnNode) at).owner + "." + ((MethodInsnNode) at).name;
        }
        if (at.getOpcode() == Opcodes.GETFIELD && ((FieldInsnNode) at).desc.equals(Insert.STRING)) {
            return ((FieldInsnNode) at).owner + "." + ((FieldInsnNode) at).name;
        }
        return null;
    }
}
