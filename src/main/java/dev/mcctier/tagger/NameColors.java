package dev.mcctier.tagger;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * The custom name colors players set on the website (GET /api/name-colors).
 * Solid, gradient and rainbow names are painted letter by letter; "flow"/"hue" styles animate.
 */
public final class NameColors {
    private NameColors() {}

    public record Spec(String mode, int[] colors, String type, double seconds, boolean bold, boolean italic, int glow, int glowColor) {}

    private static final int[] RAINBOW = {0xFF4D4D, 0xFFB84D, 0xF5E642, 0x4DFF88, 0x4DC3FF, 0xA97BFF, 0xFF4DC8};
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private static volatile Map<String, Spec> MAP = Map.of();
    private static volatile boolean fetching = false;

    public static Spec find(String playerName) {
        if (playerName == null) return null;
        return MAP.get(playerName.toLowerCase(Locale.ROOT));
    }

    public static int count() {
        return MAP.size();
    }

    // ===== Loading =====

    /** https://host/api/mod/data -> https://host/api/name-colors */
    private static String url() {
        String api = Config.get().apiUrl == null ? "" : Config.get().apiUrl.trim();
        int i = api.indexOf("/api/");
        String base = i >= 0 ? api.substring(0, i) : (api.endsWith("/") ? api.substring(0, api.length() - 1) : api);
        return base + "/api/name-colors";
    }

    public static void fetchAsync() {
        if (fetching) return;
        String url = url();
        HttpRequest req;
        try {
            req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(20))
                    .header("User-Agent", "Mozilla/5.0 (compatible; MCCTierTagger/1.2; Fabric mod)")
                    .header("Accept", "application/json")
                    .GET().build();
        } catch (Exception e) {
            return;
        }
        fetching = true;
        HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)).whenComplete((resp, err) -> {
            try {
                if (err != null || resp.statusCode() != 200) {
                    MCCTierTagger.LOGGER.warn("Name colors fetch failed: {}", err != null ? err.toString() : "HTTP " + resp.statusCode());
                    return;
                }
                Map<String, Spec> out = parse(resp.body());
                MAP = out;
                MCCTierTagger.LOGGER.info("Name colors updated: {} players", out.size());
            } catch (Exception e) {
                MCCTierTagger.LOGGER.warn("Could not read name colors", e);
            } finally {
                fetching = false;
            }
        });
    }

    static Map<String, Spec> parse(String json) {
        Map<String, Spec> out = new HashMap<>();
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        for (Map.Entry<String, JsonElement> e : root.entrySet()) {
            try {
                JsonObject o = e.getValue().getAsJsonObject();
                String mode = o.get("m").getAsString();
                JsonArray arr = o.getAsJsonArray("c");
                int[] cols = new int[arr.size()];
                for (int i = 0; i < cols.length; i++) cols[i] = Integer.parseInt(arr.get(i).getAsString().substring(1), 16);
                if (cols.length == 0) continue;
                String type = o.has("t") && !o.get("t").isJsonNull() ? o.get("t").getAsString() : "none";
                double secs = o.has("s") && !o.get("s").isJsonNull() ? o.get("s").getAsDouble() : 6;
                String w = o.has("w") && !o.get("w").isJsonNull() ? o.get("w").getAsString() : "bold";
                boolean italic = o.has("i") && !o.get("i").isJsonNull() && o.get("i").getAsBoolean();
                int glow = o.has("g") && !o.get("g").isJsonNull() ? Math.max(0, Math.min(3, o.get("g").getAsInt())) : 0;
                int glowColor = -1; // -1 = use each letter's own color
                if (o.has("k") && !o.get("k").isJsonNull()) {
                    String k = o.get("k").getAsString().trim();
                    if (k.matches("#[0-9a-fA-F]{6}")) glowColor = Integer.parseInt(k.substring(1), 16);
                }
                out.put(e.getKey().toLowerCase(Locale.ROOT), new Spec(mode, cols, type, Math.max(1, secs), !w.equals("normal"), italic, glow, glowColor));
            } catch (Exception ignored) {
                // skip a malformed entry, keep the rest
            }
        }
        return out;
    }

    // ===== Colors =====

    private static int lerp(int a, int b, double f) {
        int r = (int) Math.round(((a >> 16) & 255) * (1 - f) + ((b >> 16) & 255) * f);
        int g = (int) Math.round(((a >> 8) & 255) * (1 - f) + ((b >> 8) & 255) * f);
        int bl = (int) Math.round((a & 255) * (1 - f) + (b & 255) * f);
        return (r << 16) | (g << 8) | bl;
    }

    private static int sample(int[] st, double t, boolean cyclic) {
        int n = st.length;
        if (n == 1) return st[0];
        if (cyclic) t = t - Math.floor(t);
        int segs = cyclic ? n : n - 1;
        double x = Math.max(0, Math.min(1, t)) * segs;
        if (cyclic) x = t * segs;
        int i = Math.min((int) Math.floor(x), segs - 1);
        return lerp(st[i % n], st[(i + 1) % n], x - i);
    }

    private static int colorAt(Spec s, int index, int length, double phase) {
        int[] st = s.mode().equals("rainbow") ? RAINBOW : s.colors();
        if (s.mode().equals("solid") || st.length == 1) return st[0];
        double pos = length <= 1 ? 0 : (double) index / (length - 1);
        boolean animated = s.type().equals("flow") || s.type().equals("hue");
        return animated ? sample(st, pos + phase, true) : sample(st, pos, false);
    }

    // ===== Glow (colored text shadow) =====

    private static boolean shadowLooked = false;
    private static java.lang.reflect.Method shadowMethod;

    /** Style#withShadowColor, found by name so a signature change cannot break the build; no glow if missing. */
    private static Style withGlow(Style st, int rgb, int level, double pulse) {
        try {
            if (!shadowLooked) {
                shadowLooked = true;
                for (java.lang.reflect.Method m : Style.class.getMethods()) {
                    if (m.getName().equals("withShadowColor") && m.getParameterCount() == 1) { shadowMethod = m; break; }
                }
            }
            if (shadowMethod == null) return st;
            int alpha = (int) Math.max(0x20, Math.min(255, (0x60 + 0x30 * level) * pulse)); // glow 1..3, breathing with `pulse`
            return (Style) shadowMethod.invoke(st, (alpha << 24) | (rgb & 0xFFFFFF));
        } catch (Throwable t) {
            return st;
        }
    }

    // ===== Applying =====

    /**
     * Returns {@code message} with the first occurrence of {@code name} repainted in the player's
     * custom colors (everything else keeps its own style). Returns {@code message} if the name is not in it.
     */
    public static Component recolor(Component message, String name, Spec spec, boolean animate) {
        if (message == null || name == null || name.isEmpty() || spec == null) return message;

        StringBuilder plain = new StringBuilder();
        List<Style> styles = new ArrayList<>();
        message.visit((style, text) -> {
            for (int i = 0; i < text.length(); i++) styles.add(style);
            plain.append(text);
            return Optional.empty();
        }, Style.EMPTY);

        int idx = plain.indexOf(name);
        if (idx < 0) idx = plain.toString().toLowerCase(Locale.ROOT).indexOf(name.toLowerCase(Locale.ROOT));
        if (idx < 0) return message;

        double phase = 0;
        if (animate && (spec.type().equals("flow") || spec.type().equals("hue"))) {
            long period = (long) (spec.seconds() * 1000);
            phase = (System.currentTimeMillis() % period) / (double) period;
        }

        MutableComponent out = Component.empty();
        StringBuilder run = new StringBuilder();
        Style runStyle = null;
        for (int i = 0; i < plain.length(); i++) {
            Style st = styles.get(i);
            if (i >= idx && i < idx + name.length()) {
                int col = colorAt(spec, i - idx, name.length(), phase);
                st = st.withColor(col);
                if (spec.bold()) st = st.withBold(true);
                if (spec.italic()) st = st.withItalic(true);
            }
            if (runStyle != null && !runStyle.equals(st)) {
                out.append(Component.literal(run.toString()).setStyle(runStyle));
                run.setLength(0);
            }
            runStyle = st;
            run.append(plain.charAt(i));
        }
        if (run.length() > 0) out.append(Component.literal(run.toString()).setStyle(runStyle));
        return out;
    }

    /** A plain name painted with the player's colors (used by the menu). */
    public static Component paint(String name, Spec spec) {
        return recolor(Component.literal(name), name, spec, true);
    }
}
