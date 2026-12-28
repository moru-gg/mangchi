package gg.moru.mangchi.places;

import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.hook.Names;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Our own screens as they stand among the game's classes: under the names of a loader, given to them by what does it in
 * the game too. Java says about a class of ours that it is well made, but not that what it calls is there, nor that a
 * method that should take the place of one of the game's has its name.
 */
final class OurScreens {
    private static final String OURS = "gg/moru/mangchi/ui/game/";
    /** For a class of a library, of which nobody here knows what it has. */
    private static final String ANY = "?";

    private final GameClasses all;
    private final Map<String, Set<String>> members = new HashMap<>();
    private final List<String> wrong = new ArrayList<>();

    private OurScreens(GameClasses all) {
        this.all = all;
    }

    /** @return what is wrong with them, each with the class it is about before it */
    static List<String> wrong(Game game, GameClasses all) throws ReflectiveOperationException {
        Class<?> side = Class.forName("gg.moru.mangchi.ui.GameSide");
        String version = game.like(cast(ours(side, "versions").invoke(null)));
        Method named = ours(side, "named", String.class, String.class, int.class, Set.class);
        Map<String, String> table = cast(ours(side, "table", String.class, int.class).invoke(null, version, Names.kind()));
        String own = OURS + "v" + version.replace('.', '_') + "/";
        OurScreens screens = new OurScreens(all);
        Map<String, ClassNode> types = new HashMap<>();
        for (List<String> open = new ArrayList<>(Arrays.asList("GameScreen", "GameCorner", "GameDoor", "GameOver")); !open.isEmpty(); ) {
            String type = open.remove(0);
            if (types.containsKey(type)) {
                continue;
            }
            Set<String> others = new HashSet<>();
            byte[] bytes = (byte[]) named.invoke(null, type, version, Names.kind(), others);
            ClassNode node = node(bytes);
            all.add(node.name, bytes);
            types.put(type, node);
            open.addAll(others);
            screens.names(type, node(all.resource(own + type + ".class")), node, table, own);
        }
        types.forEach(screens::look);
        return screens.wrong;
    }

    @SuppressWarnings("unchecked")
    private static <T> T cast(Object value) {
        return (T) value;
    }

    private static Method ours(Class<?> type, String name, Class<?>... parameters) throws NoSuchMethodException {
        Method method = type.getDeclaredMethod(name, parameters);
        method.setAccessible(true);
        return method;
    }

    private static ClassNode node(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.SKIP_DEBUG);
        return node;
    }

    /** Whether each method of ours that the table knows has the name that it says. */
    private void names(String type, ClassNode before, ClassNode after, Map<String, String> table, String own) {
        for (int i = 0; i < before.methods.size(); i++) {
            MethodNode method = before.methods.get(i);
            String name = table.get((OURS + type + "." + method.name + method.desc).replace(own, OURS));
            if (name != null && !after.methods.get(i).name.equals(name)) {
                wrong.add(type + ": " + method.name + " has to be " + name + " here, or the game never calls it");
            }
        }
    }

    private void look(String type, ClassNode node) {
        try {
            Class.forName(node.name.replace('/', '.'), false, all).getDeclaredMethods();
        } catch (ClassNotFoundException | LinkageError problem) {
            wrong.add(type + ": " + problem);
        }
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode at : method.instructions.toArray()) {
                if (at instanceof MethodInsnNode) {
                    MethodInsnNode call = (MethodInsnNode) at;
                    need(type, call.owner, call.name + call.desc);
                } else if (at instanceof FieldInsnNode) {
                    FieldInsnNode field = (FieldInsnNode) at;
                    need(type, field.owner, field.name + ":" + field.desc);
                } else if (at instanceof InvokeDynamicInsnNode) {
                    lambda(type, (InvokeDynamicInsnNode) at);
                }
            }
        }
        if ((node.access & Opcodes.ACC_ABSTRACT) == 0) {
            Set<String> open = new TreeSet<>();
            Set<String> made = new HashSet<>();
            gather(node.name, open, made);
            open.removeAll(made);
            open.forEach(one -> wrong.add(type + ": has no " + one + ", which the game calls"));
        }
    }

    private void lambda(String type, InvokeDynamicInsnNode at) {
        for (Object argument : at.bsmArgs) {
            if (argument instanceof Handle) {
                Handle of = (Handle) argument;
                need(type, of.getOwner(), of.getName() + (of.getTag() <= Opcodes.H_PUTSTATIC ? ":" : "") + of.getDesc());
            }
        }
        if (at.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory")) {
            need(type, Type.getReturnType(at.desc).getInternalName(), at.name + ((Type) at.bsmArgs[0]).getDescriptor());
        }
    }

    private void need(String type, String owner, String member) {
        Set<String> there = owner.startsWith("[") ? Set.of(ANY) : members(owner);
        if (!there.contains(member) && !there.contains(ANY)) {
            wrong.add(type + ": " + owner + " has no " + member);
        }
    }

    /** What a class has, with what it gets from above. */
    private Set<String> members(String type) {
        Set<String> known = members.get(type);
        if (known == null) {
            known = new HashSet<>();
            byte[] bytes = all.find(type);
            if (bytes == null) {
                ofJava(type, known, known);
            } else {
                ClassNode node = node(bytes);
                for (MethodNode method : node.methods) {
                    known.add(method.name + method.desc);
                }
                for (FieldNode field : node.fields) {
                    known.add(field.name + ":" + field.desc);
                }
                known.addAll(members(node.superName));
                for (String face : node.interfaces) {
                    known.addAll(members(face));
                }
            }
            members.put(type, known);
        }
        return known;
    }

    /** @param open gets what is only said there, and {@code made} what can be called */
    private void gather(String type, Set<String> open, Set<String> made) {
        byte[] bytes = all.find(type);
        if (bytes == null) {
            ofJava(type, open, made);
            return;
        }
        ClassNode node = node(bytes);
        for (MethodNode method : node.methods) {
            ((method.access & Opcodes.ACC_ABSTRACT) != 0 ? open : made).add(method.name + method.desc);
        }
        gather(node.superName, open, made);
        for (String face : node.interfaces) {
            gather(face, open, made);
        }
    }

    private static void ofJava(String type, Set<String> open, Set<String> made) {
        try {
            Class<?> known = Class.forName(type.replace('/', '.'), false, OurScreens.class.getClassLoader());
            for (Method method : known.getMethods()) {
                (Modifier.isAbstract(method.getModifiers()) ? open : made).add(method.getName() + Type.getMethodDescriptor(method));
            }
            for (Method method : known.getDeclaredMethods()) {
                (Modifier.isAbstract(method.getModifiers()) ? open : made).add(method.getName() + Type.getMethodDescriptor(method));
            }
            for (java.lang.reflect.Constructor<?> constructor : known.getDeclaredConstructors()) {
                made.add("<init>" + Type.getConstructorDescriptor(constructor));
            }
            for (java.lang.reflect.Field field : known.getFields()) {
                made.add(field.getName() + ":" + Type.getDescriptor(field.getType()));
            }
        } catch (ClassNotFoundException | LinkageError ofALibrary) {
            made.add(ANY);
        }
    }
}
