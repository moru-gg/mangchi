package gg.moru.mangchi.mods;

import java.lang.invoke.CallSite;
import java.lang.invoke.ConstantCallSite;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Called by the classes that {@link RepairRewriter} has changed. */
public final class Repairs {
    static final String ICONS = "mcjty.lib.tooltips.ClientTooltipIcon";
    private static final String GAUGE = "mekanism.client.gui.element.gauge.GuiTankGauge";

    /** Whether the items of McJtyLib's tooltips are drawn in a place of their own. */
    static volatile boolean haveRoom;

    private Repairs() {}

    /**
     * How high a row of items is.
     *
     * @param items pairs of an item and a number that is drawn below it, unless it is negative
     */
    public static int row(List<?> items) {
        for (Object item : items) {
            Object below = ((Map.Entry<?, ?>) item).getValue();
            if (below instanceof Integer && (Integer) below >= 0) {
                return 37;
            }
        }
        return 20;
    }

    public static int height(List<?> items, int perLine) {
        return perLine <= 0 ? 1 : Math.max(1, (items.size() + perLine - 1) / perLine * row(items));
    }

    /** Whether a tooltip needs no empty lines for its items. */
    public static boolean needNoLines(List<?> items, Object tooltips) {
        if (!items.isEmpty() && !haveRoom) {
            try {
                // Only when it is loaded does anybody know whether they have room.
                Class.forName(ICONS, false, tooltips.getClass().getClassLoader());
            } catch (ClassNotFoundException | LinkageError other) {
                return false;
            }
        }
        return items.isEmpty() || haveRoom;
    }

    /** The mod of a block, as it stands behind the block's name. */
    public static String modOf(Object block) {
        // mekanism:steel_casing[facing=north]
        String id = block.toString().split(":")[0];
        return " §7(" + (id.equals("minecraft") ? "Minecraft" : nameOf(id, block.getClass().getClassLoader())) + ")";
    }

    private static String nameOf(String mod, ClassLoader game) {
        for (String loader : new String[] {"net.neoforged.fml.ModList", "net.minecraftforge.fml.ModList"}) {
            try {
                Class<?> list = Class.forName(loader, false, game);
                Optional<?> found = (Optional<?>) list.getMethod("getModContainerById", String.class)
                        .invoke(list.getMethod("get").invoke(null), mod);
                if (found.isPresent()) {
                    Object about = ask(found.get(), "getModInfo");
                    return (String) ask(about, "getDisplayName");
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError other) {
                // Another loader; then the id has to do.
            }
        }
        return mod;
    }

    private static Object ask(Object of, String method) throws ReflectiveOperationException {
        return of.getClass().getMethod(method).invoke(of);
    }

    /** Links {@code element.mouseClicked(x, y, button)}, which a gauge is not asked. */
    public static CallSite click(MethodHandles.Lookup caller, String name, MethodType type, MethodHandle element)
            throws ReflectiveOperationException {
        MethodHandle isGauge = MethodHandles.lookup()
                .findStatic(Repairs.class, "isGauge", MethodType.methodType(boolean.class, Object.class))
                .asType(MethodType.methodType(boolean.class, type.parameterType(0)));
        MethodHandle nothing = MethodHandles.dropArguments(
                MethodHandles.constant(boolean.class, false), 0, type.parameterList());
        return new ConstantCallSite(MethodHandles.guardWithTest(isGauge, nothing, element.asType(type)));
    }

    static boolean isGauge(Object element) {
        for (Class<?> type = element.getClass(); type != null; type = type.getSuperclass()) {
            if (type.getName().equals(GAUGE)) {
                return true;
            }
        }
        return false;
    }
}
