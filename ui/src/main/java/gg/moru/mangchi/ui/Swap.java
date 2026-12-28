package gg.moru.mangchi.ui;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/** Puts something else into the fields of others, and back again. The game, its screens and what is on them all keep the font that they got. */
public final class Swap {
    private final Class<?> kind;
    private final UnaryOperator<Object> other;
    /** The fields of a class with one of that kind, and those that may have something with one in it. */
    private final Map<Class<?>, Field[]> places = new HashMap<>();
    private final Map<Class<?>, Field[]> parts = new HashMap<>();

    /** Where something else is now: in what, in which field, what that is, and what belongs there. */
    private final List<Object> holders = new ArrayList<>();
    private final List<Field> fields = new ArrayList<>();
    private final List<Object> others = new ArrayList<>();
    private final List<Object> values = new ArrayList<>();

    /** @param other what comes in the place of one; the same when that is to stay */
    public Swap(Class<?> kind, UnaryOperator<Object> other) {
        this.kind = kind;
        this.other = other;
    }

    /**
     * @param holder may be null, and has none then. One of that kind is left as it is: what stands in for another one has that in a
     *     field, and would get itself there. So have those that mods have put around one.
     */
    public void in(Object holder) {
        if (holder == null || kind.isInstance(holder)) {
            return;
        }
        for (Field field : places.computeIfAbsent(holder.getClass(), type -> find(type, Object.class, kind))) {
            try {
                Object value = field.get(holder);
                Object other = value == null ? null : this.other.apply(value);
                if (other != value) {
                    field.set(holder, other);
                    holders.add(holder);
                    fields.add(field);
                    others.add(other);
                    values.add(value);
                }
            } catch (IllegalAccessException fixed) {
                // Java lets nobody change what a lambda or a record has.
                places.put(holder.getClass(), new Field[0]);
                return;
            }
        }
    }

    /** The same in everything that something has. @param end of its classes the first that is not looked at */
    public void inParts(Object whole, Class<?> end) {
        for (Field field : parts.computeIfAbsent(whole.getClass(), type -> find(type, end, null))) {
            try {
                Object part = field.get(whole);
                if (part instanceof List) {
                    ((List<?>) part).forEach(this::in);
                } else {
                    in(part);
                }
            } catch (IllegalAccessException impossible) {
                throw new IllegalStateException(impossible);
            }
        }
    }

    /** Everybody has his own again, but for who has got another one meanwhile. */
    public void back() {
        for (int i = 0; i < fields.size(); i++) {
            try {
                if (fields.get(i).get(holders.get(i)) == others.get(i)) {
                    fields.get(i).set(holders.get(i), values.get(i));
                }
            } catch (IllegalAccessException impossible) {
                throw new IllegalStateException(impossible);
            }
        }
        holders.clear();
        fields.clear();
        others.clear();
        values.clear();
    }

    /** @param kind null for whatever is an object */
    private static Field[] find(Class<?> type, Class<?> end, Class<?> kind) {
        List<Field> found = new ArrayList<>();
        for (Class<?> one = type; one != null && one != end; one = one.getSuperclass()) {
            try {
                for (Field field : one.getDeclaredFields()) {
                    if (!Modifier.isStatic(field.getModifiers()) && (kind == null ? !field.getType().isPrimitive() : field.getType() == kind)) {
                        field.setAccessible(true);
                        found.add(field);
                    }
                }
            } catch (RuntimeException | LinkageError closed) {
                // It lets nobody look into it, or is made for a mod that is not there.
            }
        }
        return found.toArray(new Field[0]);
    }
}
