package dev.mcctier.tagger;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Mod config, stored at config/mcctier-tagger/config.json. */
public class Config {
    /** Public feed meant for the mod (same data as the site, served to any client). */
    public static final String DEFAULT_API_URL = "https://mcctiers.us.ci/api/mod/data";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Config instance;

    public boolean tagsEnabled = true;       // tier in the nametag above players
    public boolean chatTagsEnabled = true;   // [HT1] chip in chat
    public boolean showSelf = true;          // also tag yourself
    public boolean showRegion = false;       // [NA] in front of the tier
    public boolean showGamemode = true;      // "Pot HT1 | Name"
    public boolean showMarks = true;         // (R) retired / (P) peak in front of the tier
    public boolean showIcons = true;         // gamemode icon in front of the tier
    public boolean nameColorsEnabled = true; // custom name colors from the website
    public String displayMode = "best";      // "best" or a gamemode id (pot, sword, ...)
    public String minTier = "NONE";          // hide tags below this tier ("NONE" = show all)

    public boolean selfEnabled = false;      // show a custom tier for yourself
    public String selfGamemode = "pot";
    public String selfTier = "HT1";

    public String apiUrl = DEFAULT_API_URL;
    public int autoRefreshMinutes = 10;      // 0 = only on startup / /mctier fetch

    public static Config get() {
        if (instance == null) load();
        return instance;
    }

    public static Path configDir() {
        return FabricLoader.getInstance().getConfigDir().resolve("mcctier-tagger");
    }

    public static Path tierlistPath() {
        return configDir().resolve("tierlist.json");
    }

    public static void load() {
        try {
            Path p = configDir().resolve("config.json");
            if (Files.exists(p)) {
                instance = GSON.fromJson(Files.readString(p), Config.class);
            }
        } catch (Exception e) {
            MCCTierTagger.LOGGER.warn("Failed to read config, using defaults", e);
        }
        if (instance == null) instance = new Config();

        // Migrate old configs: blank URL (old default) or the gated /api/data endpoint -> public mod feed
        boolean dirty = false;
        String url = instance.apiUrl == null ? "" : instance.apiUrl.trim();
        if (url.isEmpty()) {
            instance.apiUrl = DEFAULT_API_URL;
            dirty = true;
        } else if (url.endsWith("/api/data")) {
            instance.apiUrl = url.substring(0, url.length() - "/api/data".length()) + "/api/mod/data";
            dirty = true;
        }
        if (instance.displayMode == null || instance.displayMode.isBlank()) instance.displayMode = "best";
        if (instance.minTier == null || instance.minTier.isBlank()) instance.minTier = "NONE";
        if (dirty) instance.save();
    }

    public void save() {
        try {
            Files.createDirectories(configDir());
            Files.writeString(configDir().resolve("config.json"), GSON.toJson(this));
        } catch (IOException e) {
            MCCTierTagger.LOGGER.warn("Failed to save config", e);
        }
    }
}
