package dev.mcctier.tagger;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Tierlist storage. Loads config/mcctier-tagger/tierlist.json (same shape as the website's
 * /api/data), and downloads the live list from the configured API URL.
 * Pure Java (no Minecraft types); readers always see a complete, immutable snapshot.
 */
public final class TierData {
    private static final Gson GSON = new Gson();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private static volatile Map<String, PlayerEntry> BY_NAME = Map.of();
    private static volatile List<PlayerEntry> LIST = List.of();
    private static volatile boolean fetching = false;
    private static volatile long lastFetchAttempt = 0;

    private TierData() {}

    // ===== Data access =====

    public static PlayerEntry find(String playerName) {
        if (playerName == null) return null;
        return BY_NAME.get(playerName.toLowerCase(Locale.ROOT));
    }

    public static List<PlayerEntry> list() {
        return LIST;
    }

    public static boolean isEmpty() {
        return LIST.isEmpty();
    }

    public static boolean isFetching() {
        return fetching;
    }

    public static List<PlayerEntry> search(String query, int limit) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<PlayerEntry> out = new ArrayList<>();
        for (PlayerEntry e : LIST) {
            if (q.isEmpty() || e.name.toLowerCase(Locale.ROOT).contains(q)) out.add(e);
        }
        out.sort(Comparator.comparingInt(PlayerEntry::rankPoints).reversed());
        return out.size() > limit ? new ArrayList<>(out.subList(0, limit)) : out;
    }

    public static List<String> suggestions(String prefixLower) {
        List<String> out = new ArrayList<>();
        for (PlayerEntry e : LIST) {
            if (prefixLower.isEmpty() || e.name.toLowerCase(Locale.ROOT).startsWith(prefixLower)) out.add(e.name);
            if (out.size() >= 50) break;
        }
        return out;
    }

    // ===== Loading from disk =====

    /** Reloads tierlist.json; extracts the bundled demo list on first run. */
    public static void reload() {
        Path p = Config.tierlistPath();
        try {
            if (!Files.exists(p)) {
                Files.createDirectories(p.getParent());
                extractSample(p);
            }
            if (Files.exists(p)) {
                apply(parse(Files.readString(p, StandardCharsets.UTF_8)));
                MCCTierTagger.LOGGER.info("Loaded tierlist from disk: {} players", LIST.size());
            }
        } catch (Exception e) {
            MCCTierTagger.LOGGER.warn("Failed to load tierlist from {}", p, e);
        }
    }

    private static void extractSample(Path target) {
        try (InputStream in = TierData.class.getResourceAsStream("/assets/mcctiertagger/tierlist_sample.json")) {
            if (in != null) Files.copy(in, target);
        } catch (IOException e) {
            MCCTierTagger.LOGGER.warn("Could not extract bundled sample tierlist", e);
        }
    }

    // ===== Parsing =====

    private static List<PlayerEntry> parse(String json) {
        List<PlayerEntry> out = new ArrayList<>();
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        readPlayers(root.get("players"), out);
        readPlayers(root.get("retiredPlayers"), out); // retired players still have tiers worth showing
        return out;
    }

    private static void readPlayers(JsonElement el, List<PlayerEntry> out) {
        if (el == null || !el.isJsonArray()) return;
        JsonArray players = el.getAsJsonArray();
        for (JsonElement item : players) {
            if (!item.isJsonObject()) continue;
            PlayerEntry p = GSON.fromJson(item, PlayerEntry.class);
            if (p == null || p.name == null || p.name.isEmpty()) continue;
            if (p.tiers == null) p.tiers = new HashMap<>();
            if (p.peakTiers == null) p.peakTiers = new HashMap<>();
            if (p.tiersRetired == null) p.tiersRetired = new HashMap<>();
            Map<String, String> norm = new HashMap<>();
            for (Map.Entry<String, String> e : p.tiers.entrySet()) {
                if (e.getKey() == null || e.getValue() == null) continue;
                String base = TierColors.baseTier(e.getValue());
                if (!TierColors.isTier(base)) continue;
                String gm = e.getKey().toLowerCase(Locale.ROOT);
                norm.put(gm, base);
                String raw = e.getValue().trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", "");
                if (raw.startsWith("RHT") || raw.startsWith("RLT")) p.tiersRetired.put(gm, true);
                else if (raw.startsWith("PHT") || raw.startsWith("PLT") || raw.startsWith("PEAK")) p.peakTiers.putIfAbsent(gm, base);
            }
            p.tiers = norm;
            out.add(p);
        }
    }

    private static void apply(List<PlayerEntry> entries) {
        Map<String, PlayerEntry> map = new HashMap<>();
        for (PlayerEntry p : entries) map.putIfAbsent(p.name.toLowerCase(Locale.ROOT), p);
        BY_NAME = map;
        LIST = List.copyOf(entries);
    }

    // ===== Live fetch =====

    /**
     * Downloads the tierlist in the background. {@code out} (may be null) gets status lines;
     * it is called from the HTTP thread, so hop to the game thread before touching the UI.
     */
    public static void fetchAsync(Consumer<String> out) {
        String url = Config.get().apiUrl;
        if (url == null || url.isBlank()) {
            say(out, "§e[MCCTier] §7No API URL set. Use §f/mctier url <url>§7.");
            return;
        }
        if (fetching) return;
        if (out == null && System.currentTimeMillis() - lastFetchAttempt < 15_000) return; // throttle background retries
        fetching = true;
        lastFetchAttempt = System.currentTimeMillis();
        say(out, "§9[MCCTier] §7Fetching tierlist from §f" + url + "§7...");

        HttpRequest.Builder rb;
        try {
            rb = HttpRequest.newBuilder(URI.create(url.trim()))
                    .timeout(Duration.ofSeconds(20))
                    .header("User-Agent", "Mozilla/5.0 (compatible; MCCTierTagger/1.1; Fabric mod)")
                    .header("Accept", "application/json");
            URI uri = URI.create(url.trim());
            String origin = uri.getScheme() + "://" + uri.getHost() + (uri.getPort() > 0 ? ":" + uri.getPort() : "");
            rb.header("Origin", origin).header("Referer", origin + "/"); // lets the gated /api/data accept us too
        } catch (Exception e) {
            fetching = false;
            say(out, "§c[MCCTier] §7Invalid API URL: §f" + url);
            return;
        }

        HTTP.sendAsync(rb.GET().build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> {
                    try {
                        if (err != null) {
                            say(out, "§c[MCCTier] §7Fetch failed: §f" + rootMessage(err));
                            MCCTierTagger.LOGGER.warn("Tierlist fetch failed", err);
                            return;
                        }
                        if (resp.statusCode() != 200) {
                            String hint = url.endsWith("/api/data")
                                    ? " §7(use §f/mctier url " + url.replace("/api/data", "/api/mod/data") + "§7)" : "";
                            say(out, "§c[MCCTier] §7Fetch failed: HTTP §f" + resp.statusCode() + hint);
                            MCCTierTagger.LOGGER.warn("Tierlist fetch HTTP {} from {}", resp.statusCode(), url);
                            return;
                        }
                        List<PlayerEntry> parsed = parse(resp.body()); // parse first: never overwrite a good file with garbage
                        if (parsed.isEmpty()) {
                            say(out, "§c[MCCTier] §7The API answered but the list is empty - keeping the old list.");
                            return;
                        }
                        apply(parsed);
                        Path p = Config.tierlistPath();
                        Files.createDirectories(p.getParent());
                        Files.writeString(p, resp.body(), StandardCharsets.UTF_8);
                        say(out, "§a[MCCTier] §7Tierlist updated: §f" + parsed.size() + "§7 players.");
                        MCCTierTagger.LOGGER.info("Tierlist updated from API: {} players", parsed.size());
                    } catch (Exception ex) {
                        say(out, "§c[MCCTier] §7Could not read the tierlist: §f" + rootMessage(ex));
                        MCCTierTagger.LOGGER.warn("Tierlist fetch processing failed", ex);
                    } finally {
                        fetching = false;
                    }
                });
    }

    private static void say(Consumer<String> out, String msg) {
        if (out != null) out.accept(msg);
    }

    private static String rootMessage(Throwable t) {
        Throwable r = t;
        while (r.getCause() != null) r = r.getCause();
        return r.getMessage() == null ? r.getClass().getSimpleName() : r.getMessage();
    }
}
