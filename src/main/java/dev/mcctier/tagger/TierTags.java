package dev.mcctier.tagger;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.Locale;

/** Builds the tier text shown in nametags and chat. */
public final class TierTags {
    private TierTags() {}

    /** What to show for one player. */
    public record Pick(String gamemode, String tier, String region, char mark) {}

    private static MutableComponent colored(String text, int rgb) {
        return Component.literal(text).withStyle(style -> style.withColor(rgb));
    }

    /** Decides which gamemode/tier (if any) to show for a player. */
    public static Pick pick(String playerName, boolean self) {
        Config cfg = Config.get();
        if (playerName == null || playerName.isEmpty()) return null;
        if (self && !cfg.showSelf) return null;

        PlayerEntry entry = TierData.find(playerName);
        String region = entry != null && entry.region != null && !entry.region.isBlank() ? entry.region : null;

        if (self && cfg.selfEnabled && TierColors.isTier(cfg.selfTier)) {
            return new Pick(cfg.selfGamemode, TierColors.baseTier(cfg.selfTier), region, (char) 0);
        }
        if (entry == null || entry.tiers.isEmpty()) return null;

        String gm = null;
        if (!"best".equalsIgnoreCase(cfg.displayMode) && entry.tiers.containsKey(cfg.displayMode.toLowerCase(Locale.ROOT))) {
            gm = cfg.displayMode.toLowerCase(Locale.ROOT);
        }
        if (gm == null) gm = entry.bestGamemode();
        if (gm == null) return null;
        String tier = entry.tiers.get(gm);
        if (tier == null || !TierColors.isTier(tier)) return null;

        if (!"NONE".equalsIgnoreCase(cfg.minTier) && TierColors.tierPoints(entry.bestTier()) < TierColors.tierPoints(cfg.minTier)) {
            return null;
        }
        char mark = entry.markFor(gm);
        if (mark == 'P') tier = TierColors.baseTier(entry.peakTiers.get(gm)); // demoted: show the peak tier, e.g. "(P) LT2"
        return new Pick(gm, tier, region, mark);
    }

    private static boolean iconOn(Pick p, Config cfg) {
        return cfg.showIcons && Icons.charFor(p.gamemode()) != 0 && Icons.glyph(p.gamemode()) != null;
    }

    private static boolean markOn(Pick p, Config cfg) {
        return cfg.showMarks && p.mark() != 0;
    }

    private static int markColor(char mark) {
        return mark == 'P' ? 0xF59E0B : TierColors.TEXT_MUTED; // P = gold, R = gray
    }

    private static String plainPrefix(Pick p, Config cfg) {
        StringBuilder sb = new StringBuilder();
        if (cfg.showRegion && p.region() != null) sb.append('[').append(p.region()).append("] ");
        if (iconOn(p, cfg)) sb.append(Icons.charFor(p.gamemode())).append(' ');
        if (cfg.showGamemode) sb.append(TierColors.gamemodeName(p.gamemode())).append(' ');
        if (markOn(p, cfg)) sb.append('(').append(p.mark()).append(") ");
        sb.append(p.tier()).append(" | ");
        return sb.toString();
    }

    /** Nametag / display name: "[icon] (R) Pot HT1 | Name" ((R) retired / (P) peak, optional), with the player's custom name color if they have one. */
    public static Component nametag(String playerName, Component original, boolean self) {
        Config cfg = Config.get();
        if (original == null) return original;

        Component base = original;
        if (cfg.nameColorsEnabled) {
            NameColors.Spec nc = NameColors.find(playerName);
            if (nc != null) base = NameColors.recolor(original, playerName, nc, true);
        }
        if (!cfg.tagsEnabled) return base;
        Pick p = pick(playerName, self);
        if (p == null) return base;
        if (original.getString().startsWith(plainPrefix(p, cfg))) return base; // already tagged

        MutableComponent out = Component.empty();
        if (cfg.showRegion && p.region() != null) {
            out.append(colored("[" + p.region() + "] ", TierColors.regionColor(p.region())));
        }
        if (iconOn(p, cfg)) {
            out.append(Icons.glyph(p.gamemode()));
            out.append(Component.literal(" "));
        }
        if (cfg.showGamemode) {
            out.append(colored(TierColors.gamemodeName(p.gamemode()) + " ", TierColors.TEXT_MUTED));
        }
        if (markOn(p, cfg)) out.append(colored("(" + p.mark() + ") ", markColor(p.mark())));
        out.append(colored(p.tier(), TierColors.tierColor(p.tier())));
        out.append(colored(" | ", TierColors.TEXT_MUTED));
        out.append(base);
        return out;
    }

    /** Chat: colors the sender's name and prepends "[icon][HT1] " when the line starts with a ranked player's name. */
    public static Component chat(Component message) {
        Config cfg = Config.get();
        if (message == null || (!cfg.chatTagsEnabled && !cfg.nameColorsEnabled)) return message;
        String plain = message.getString();
        if (plain.isEmpty() || isAlreadyTagged(plain)) return message;

        String me = null;
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null) me = mc.player.getName().getString();

        // only look at the sender part of the line (before the first ':' '>' '»' '|')
        int limit = Math.min(plain.length(), 80);
        int cut = limit;
        for (int i = 0; i < limit; i++) {
            char c = plain.charAt(i);
            if (c == ':' || c == '>' || c == '\u00BB' || c == '|') { cut = i; break; }
        }

        int i = 0;
        while (i < cut) {
            if (!isNameChar(plain.charAt(i))) { i++; continue; }
            int j = i;
            while (j < cut && isNameChar(plain.charAt(j))) j++;
            if (j - i >= 3 && j - i <= 16) {
                String token = plain.substring(i, j);
                Pick p = cfg.chatTagsEnabled ? pick(token, me != null && token.equalsIgnoreCase(me)) : null;
                NameColors.Spec nc = cfg.nameColorsEnabled ? NameColors.find(token) : null;
                if (p != null || nc != null) {
                    Component out = message;
                    if (nc != null) out = NameColors.recolor(out, token, nc, false);
                    if (p != null) {
                        MutableComponent chip = Component.empty();
                        if (iconOn(p, cfg)) chip.append(Icons.glyph(p.gamemode()));
                        chip.append(colored("[" + p.tier() + "] ", TierColors.tierColor(p.tier())));
                        out = Component.empty().append(chip).append(out);
                    }
                    return out;
                }
            }
            i = j;
        }
        return message;
    }

    /** One line for the menu: icon, name (in its custom color), best tier and points. */
    public static Component summary(PlayerEntry e) {
        Config cfg = Config.get();
        MutableComponent line = Component.empty();
        String gm = e.bestGamemode();
        if (gm != null && cfg.showIcons && Icons.glyph(gm) != null) {
            line.append(Icons.glyph(gm));
            line.append(Component.literal(" "));
        }
        NameColors.Spec nc = cfg.nameColorsEnabled ? NameColors.find(e.name) : null;
        line.append(nc != null ? NameColors.paint(e.name, nc) : colored(e.name, TierColors.TEXT_MAIN));
        if (gm != null) {
            String tier = e.tiers.get(gm);
            line.append(colored("  " + TierColors.gamemodeName(gm) + " ", TierColors.TEXT_MUTED));
            line.append(colored(tier, TierColors.tierColor(tier)));
        }
        line.append(colored("  " + e.rankPoints() + " pts  ", TierColors.TEXT_MUTED));
        line.append(colored(TierColors.rankName(e.rank()), TierColors.rankColor(e.rank())));
        return line;
    }

    private static boolean isAlreadyTagged(String s) {
        int o = 0; // skip a leading gamemode icon glyph / spaces
        while (o < s.length() && (Icons.isGlyph(s.charAt(o)) || s.charAt(o) == ' ')) o++;
        return s.length() >= o + 5 && s.charAt(o) == '[' && (s.charAt(o + 1) == 'H' || s.charAt(o + 1) == 'L') && s.charAt(o + 2) == 'T'
                && s.charAt(o + 3) >= '1' && s.charAt(o + 3) <= '5' && s.charAt(o + 4) == ']';
    }

    private static boolean isNameChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }
}
