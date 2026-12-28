package gg.moru.mangchi.ui.game;

import com.mojang.blaze3d.platform.GlStateManager;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import org.lwjgl.opengl.GL11;

/** What is cut off as the game draws: a list draws the lines at its edges whole, and shows a part of them. */
final class Cut {
    private static final int BOX = 3088;
    private static final int[] box = new int[4];
    /** The game remembers whether it has turned that on, and is quicker to ask than OpenGL. Null where it does so in another way. */
    private static Object mode;
    private static Field isOn;

    static {
        try {
            for (Field group : GlStateManager.class.getDeclaredFields()) {
                if (Modifier.isStatic(group.getModifiers()) && isPart(group.getType())) {
                    group.setAccessible(true);
                    look(group.get(null));
                }
            }
        } catch (IllegalAccessException | RuntimeException changed) {
            mode = null;
        }
    }

    private Cut() {}

    /** Whether it is a class of the game that is only there for that. */
    private static boolean isPart(Class<?> type) {
        return type.getName().startsWith(GlStateManager.class.getName() + "$");
    }

    private static void look(Object group) throws IllegalAccessException {
        for (Field part : group.getClass().getDeclaredFields()) {
            if (!isPart(part.getType())) {
                continue;
            }
            part.setAccessible(true);
            Object one = part.get(group);
            Field number = only(part.getType(), int.class);
            Field state = only(part.getType(), boolean.class);
            if (number != null && state != null && number.getInt(one) == GL11.GL_SCISSOR_TEST) {
                mode = one;
                isOn = state;
            }
        }
    }

    private static Field only(Class<?> of, Class<?> type) {
        for (Field field : of.getDeclaredFields()) {
            if (field.getType() == type) {
                field.setAccessible(true);
                return field;
            }
        }
        return null;
    }

    /** @return left, top, right and bottom of what is left, in the window's pixels; null for all of it */
    static float[] now(int down) throws IllegalAccessException {
        if (mode == null || !isOn.getBoolean(mode)) {
            return null;
        }
        GL11.glGetIntegerv(BOX, box);
        return new float[] {box[0], down - box[1] - box[3], box[0] + box[2], down - box[1]};
    }
}
