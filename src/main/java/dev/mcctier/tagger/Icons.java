package dev.mcctier.tagger;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gamemode icons drawn inside text through a bitmap font (assets/mcctiertagger/font/icons.json),
 * which points at textures/gui/icons/gm_*.png. The component is built from JSON so it does not
 * depend on the Style/font API, which changes between Minecraft versions.
 */
public final class Icons {
    private Icons() {}

    private static final Map<String, Component> CACHE = new ConcurrentHashMap<>();

    /** The private-use character that the font maps to this gamemode's icon, or 0 if there is none. */
    public static char charFor(String gamemode) {
        if (gamemode == null) return 0;
        int i = 0;
        for (String id : TierColors.GAMEMODES.keySet()) {
            if (id.equals(gamemode.toLowerCase())) return (char) (0xE000 + i);
            i++;
        }
        return 0;
    }

    public static boolean isGlyph(char c) {
        return c >= 0xE000 && c <= 0xE0FF;
    }

    /** Icon component for a gamemode id, or null when it cannot be built (then callers just skip it). */
    public static Component glyph(String gamemode) {
        char ch = charFor(gamemode);
        if (ch == 0) return null;
        String key = gamemode.toLowerCase();
        Component cached = CACHE.get(key);
        if (cached != null) return cached;
        try {
            JsonObject o = new JsonObject();
            o.addProperty("text", String.valueOf(ch));
            o.addProperty("font", "mcctiertagger:icons");
            o.addProperty("color", "white");
            Component c = ComponentSerialization.CODEC.parse(JsonOps.INSTANCE, o).result().orElse(null);
            if (c != null) CACHE.put(key, c);
            return c;
        } catch (Throwable t) {
            MCCTierTagger.LOGGER.warn("Could not build icon for {}", gamemode, t);
            return null;
        }
    }

    public static List<String> ids() {
        return new ArrayList<>(TierColors.GAMEMODES.keySet());
    }
}
