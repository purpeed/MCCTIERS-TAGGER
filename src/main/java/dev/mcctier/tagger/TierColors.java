package dev.mcctier.tagger;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Colors and constants taken from the MCCTIERS website (tier chips, ranks, regions). Pure Java, no Minecraft types. */
public final class TierColors {
    private TierColors() {}

    public static final Map<String, Integer> POINTS = new LinkedHashMap<>();
    static {
        POINTS.put("HT1", 60); POINTS.put("LT1", 45);
        POINTS.put("HT2", 30); POINTS.put("LT2", 20);
        POINTS.put("HT3", 10); POINTS.put("LT3", 6);
        POINTS.put("HT4", 4);  POINTS.put("LT4", 3);
        POINTS.put("HT5", 2);  POINTS.put("LT5", 1);
    }

    public static final String[] BASE_TIERS = {"HT1", "LT1", "HT2", "LT2", "HT3", "LT3", "HT4", "LT4", "HT5", "LT5"};

    /** Website gamemode ids -> display names. */
    public static final Map<String, String> GAMEMODES = new LinkedHashMap<>();
    static {
        GAMEMODES.put("pot", "Pot");
        GAMEMODES.put("nethpot", "NethOP");
        GAMEMODES.put("axe", "Axe");
        GAMEMODES.put("sword", "Sword");
        GAMEMODES.put("crystal", "Vanilla");
        GAMEMODES.put("mace", "Mace");
        GAMEMODES.put("spear", "Spear");
        GAMEMODES.put("uhc", "UHC");
        GAMEMODES.put("smp", "SMP");
        GAMEMODES.put("overall", "Overall");
    }

    public static String gamemodeName(String gm) {
        return GAMEMODES.getOrDefault(gm, gm);
    }

    // tier number -> RGB (website --tier-N-foreground)
    private static final int[] TIER_FG = {0xF0B857, 0xA9B1B9, 0xD59161, 0xB1C0CC, 0xB1C0CC};

    public static final int TEXT_MAIN = 0xC2CEE1;
    public static final int TEXT_MUTED = 0x8B97A8;

    public static final int GM_PTS = 400, MASTER_PTS = 250, ACE_PTS = 100, SPEC_PTS = 50, CADET_PTS = 20, NOVICE_PTS = 10;

    public static int rankColor(String rank) {
        return switch (rank) {
            case "grandmaster", "master" -> 0xFDE047;
            case "ace" -> 0xFDA4AF;
            case "specialist" -> 0xD8B4FE;
            case "cadet", "novice" -> 0xC4B5FD;
            default -> 0xD1D5DB;
        };
    }

    public static String rankFor(int pts) {
        if (pts >= GM_PTS) return "grandmaster";
        if (pts >= MASTER_PTS) return "master";
        if (pts >= ACE_PTS) return "ace";
        if (pts >= SPEC_PTS) return "specialist";
        if (pts >= CADET_PTS) return "cadet";
        if (pts >= NOVICE_PTS) return "novice";
        return "rookie";
    }

    public static String rankName(String rank) {
        return switch (rank) {
            case "grandmaster" -> "Combat Grandmaster";
            case "master" -> "Combat Master";
            case "ace" -> "Combat Ace";
            case "specialist" -> "Combat Specialist";
            case "cadet" -> "Combat Cadet";
            case "novice" -> "Combat Novice";
            default -> "Rookie";
        };
    }

    public static int regionColor(String region) {
        if (region == null) return TEXT_MUTED;
        return switch (region.toUpperCase(Locale.ROOT)) {
            case "NA" -> 0xDC2626;
            case "EU" -> 0x16A34A;
            case "AS", "ASIA" -> 0x7C3AED;
            case "SA" -> 0xEA580C;
            case "OCE", "AU" -> 0x0891B2;
            default -> 0x8B98A9;
        };
    }

    /** Normalizes PHT/RHT/PLT/PEAK prefixed tiers down to plain HT1..LT5. */
    public static String baseTier(String tier) {
        if (tier == null) return null;
        String t = tier.trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", "");
        if (t.startsWith("PEAKHT")) return "HT" + t.substring(6);
        if (t.startsWith("PEAKLT")) return "LT" + t.substring(6);
        if (t.startsWith("PHT") || t.startsWith("RHT")) return "HT" + t.substring(3);
        if (t.startsWith("PLT") || t.startsWith("RLT")) return "LT" + t.substring(3);
        return t;
    }

    public static int tierPoints(String tier) {
        String base = baseTier(tier);
        return base == null ? 0 : POINTS.getOrDefault(base, 0);
    }

    public static boolean isTier(String tier) {
        return tierPoints(tier) > 0;
    }

    /** Tier number 1..5, or 0 if invalid. (HT1 -> 1; the digit is the LAST char.) */
    public static int tierNumber(String tier) {
        String base = baseTier(tier);
        if (base == null || base.length() < 3) return 0;
        int n = Character.digit(base.charAt(base.length() - 1), 10);
        return n >= 1 && n <= 5 ? n : 0;
    }

    /** RGB color of a tier, like the website chips. */
    public static int tierColor(String tier) {
        int n = tierNumber(tier);
        return n == 0 ? TEXT_MAIN : TIER_FG[n - 1];
    }
}
