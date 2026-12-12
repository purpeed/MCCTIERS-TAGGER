package dev.mcctier.tagger.gui;

import dev.mcctier.tagger.MCCTierTagger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/**
 * Opens a screen / reads the current one without hard-coding names, because Mojang moved
 * Minecraft#screen and Minecraft#setScreen around in 26.x. Looks them up once by type.
 */
public final class ScreenUtil {
    private ScreenUtil() {}

    private static boolean looked = false;
    private static Object setterOwnerField;   // null = Minecraft itself, else a public field of Minecraft
    private static Method setter;
    private static Object getterOwnerField;
    private static Method getter;
    private static Field getterField;

    private static void lookup() {
        if (looked) return;
        looked = true;
        Minecraft mc = Minecraft.getInstance();
        // candidates: Minecraft itself, then each public instance field's object (e.g. a "gui" holder)
        java.util.List<Object[]> owners = new java.util.ArrayList<>();
        owners.add(new Object[]{null, mc});
        for (Field f : Minecraft.class.getFields()) {
            if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
            try {
                Object v = f.get(mc);
                if (v != null && v.getClass().getName().startsWith("net.minecraft.client")) owners.add(new Object[]{f, v});
            } catch (Throwable ignored) {
                // skip
            }
        }
        for (Object[] o : owners) {
            Object obj = o[1];
            for (Method m : obj.getClass().getMethods()) {
                if (Modifier.isStatic(m.getModifiers())) continue;
                if (setter == null && m.getParameterCount() == 1 && m.getParameterTypes()[0] == Screen.class
                        && m.getReturnType() == void.class && m.getName().toLowerCase().contains("screen")) {
                    setter = m;
                    setterOwnerField = o[0];
                }
                if (getter == null && getterField == null && m.getParameterCount() == 0 && Screen.class.isAssignableFrom(m.getReturnType())) {
                    getter = m;
                    getterOwnerField = o[0];
                }
            }
            if (getter == null && getterField == null) {
                for (Field f : obj.getClass().getFields()) {
                    if (!Modifier.isStatic(f.getModifiers()) && Screen.class.isAssignableFrom(f.getType())) {
                        getterField = f;
                        getterOwnerField = o[0];
                        break;
                    }
                }
            }
        }
        if (setter == null) MCCTierTagger.LOGGER.warn("Could not find the screen setter on Minecraft");
    }

    private static Object owner(Object fieldOrNull, Minecraft mc) throws Exception {
        return fieldOrNull == null ? mc : ((Field) fieldOrNull).get(mc);
    }

    /** The screen that is open right now, or null. If it cannot be read, returns null. */
    public static Screen current() {
        try {
            lookup();
            Minecraft mc = Minecraft.getInstance();
            if (getter != null) return (Screen) getter.invoke(owner(getterOwnerField, mc));
            if (getterField != null) return (Screen) getterField.get(owner(getterOwnerField, mc));
        } catch (Throwable t) {
            MCCTierTagger.LOGGER.warn("Could not read the current screen", t);
        }
        return null;
    }

    public static void open(Screen screen) {
        try {
            lookup();
            if (setter == null) return;
            setter.invoke(owner(setterOwnerField, Minecraft.getInstance()), screen);
        } catch (Throwable t) {
            MCCTierTagger.LOGGER.warn("Could not open the menu", t);
        }
    }
}
