package dev.mcctier.tagger;

import dev.mcctier.tagger.command.TierCommands;
import dev.mcctier.tagger.gui.ScreenUtil;
import dev.mcctier.tagger.gui.TierScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.KeyMapping;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

public class MCCTierTagger implements ClientModInitializer {
    public static final String MOD_ID = "mcctiertagger";
    public static final Logger LOGGER = LoggerFactory.getLogger("MCCTierTagger");

    private static volatile boolean openGuiRequested = false;
    private static KeyMapping openKey;
    private long tickCounter = 0;

    /** Opens the menu on the next client tick (so it also works right after a chat command). */
    public static void requestOpenGui() {
        openGuiRequested = true;
    }

    @Override
    public void onInitializeClient() {
        LOGGER.info("MCCTier Tagger loading...");

        Config.load();
        TierData.reload();          // cached list from last time (or the demo list on first run)
        TierCommands.register();
        registerKey();

        // Load the live data right away instead of waiting for the first refresh interval
        TierData.fetchAsync(null);
        NameColors.fetchAsync();

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            tickCounter++;
            int minutes = Config.get().autoRefreshMinutes;
            if (minutes > 0 && tickCounter % (20L * 60L * minutes) == 0) {
                TierData.fetchAsync(null);
            }
            if (tickCounter % (20L * 60L * 2L) == 0) NameColors.fetchAsync(); // name colors change more often

            boolean open = openGuiRequested;
            openGuiRequested = false;
            if (openKey != null) {
                while (openKey.consumeClick()) open = true;
            }
            if (open && ScreenUtil.current() == null) {
                ScreenUtil.open(new TierScreen());
            }
        });

        LOGGER.info("MCCTier Tagger ready: {} players cached, API: {}", TierData.list().size(), Config.get().apiUrl);
    }

    /**
     * Registers the "B" key. The KeyMapping constructor and Fabric's helper class were renamed between
     * Minecraft versions, so this finds them at runtime; if it fails, /mctier gui still opens the menu.
     */
    private static void registerKey() {
        try {
            KeyMapping km = null;
            for (Constructor<?> c : KeyMapping.class.getConstructors()) {
                Class<?>[] p = c.getParameterTypes();
                if (p.length != 4 || p[0] != String.class || !p[1].isEnum() || p[2] != int.class) continue;
                Object type = null;
                for (Object e : p[1].getEnumConstants()) if (e.toString().equals("KEYSYM")) type = e;
                Object category = p[3] == String.class ? "key.categories.misc" : categoryConstant(p[3]);
                if (type == null || category == null) continue;
                km = (KeyMapping) c.newInstance("key.mcctiertagger.gui", type, 66 /* GLFW_KEY_B */, category);
                break;
            }
            if (km == null) throw new IllegalStateException("no usable KeyMapping constructor");

            for (String cls : new String[]{
                    "net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper",
                    "net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper"}) {
                try {
                    for (Method m : Class.forName(cls).getMethods()) {
                        if (Modifier.isStatic(m.getModifiers()) && m.getParameterCount() == 1
                                && m.getParameterTypes()[0].isAssignableFrom(KeyMapping.class)
                                && m.getName().toLowerCase().startsWith("register")) {
                            m.invoke(null, km);
                            openKey = km;
                            LOGGER.info("Menu key registered (default: B)");
                            return;
                        }
                    }
                } catch (ClassNotFoundException ignored) {
                    // try the next name
                }
            }
            throw new IllegalStateException("no key registration helper found");
        } catch (Throwable t) {
            LOGGER.warn("Could not register the menu key ({}). Use /mctier gui instead.", t.toString());
        }
    }

    private static Object categoryConstant(Class<?> cls) throws IllegalAccessException {
        for (String name : new String[]{"MISC", "GAMEPLAY", "UI"}) {
            try {
                Field f = cls.getField(name);
                if (Modifier.isStatic(f.getModifiers())) return f.get(null);
            } catch (NoSuchFieldException ignored) {
                // next
            }
        }
        for (Field f : cls.getFields()) {
            if (Modifier.isStatic(f.getModifiers()) && f.getType() == cls) return f.get(null);
        }
        return null;
    }
}
