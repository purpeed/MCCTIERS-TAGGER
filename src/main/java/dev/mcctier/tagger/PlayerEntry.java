package dev.mcctier.tagger;

import java.util.HashMap;
import java.util.Map;

/** One player row, same JSON shape as the website's /api/data. */
public class PlayerEntry {
    public String name;
    public String region;
    public boolean tester;
    public boolean is_cracked;
    public boolean retired;
    public int points;
    public Map<String, String> tiers = new HashMap<>();
    public Map<String, String> peakTiers = new HashMap<>();
    public Map<String, Boolean> tiersRetired = new HashMap<>();

    /** Best gamemode by tier points; ties go to the website's gamemode order. */
    public String bestGamemode() {
        String bestGm = null;
        int bestPts = 0;
        for (String gm : TierColors.GAMEMODES.keySet()) {
            String t = tiers.get(gm);
            int pts = t == null ? 0 : TierColors.tierPoints(t);
            if (pts > bestPts) {
                bestPts = pts;
                bestGm = gm;
            }
        }
        if (bestGm == null) { // unknown gamemode ids
            for (Map.Entry<String, String> e : tiers.entrySet()) {
                int pts = TierColors.tierPoints(e.getValue());
                if (pts > bestPts) { bestPts = pts; bestGm = e.getKey(); }
            }
        }
        return bestGm;
    }

    public String bestTier() {
        String gm = bestGamemode();
        return gm == null ? null : tiers.get(gm);
    }

    /**
     * 'R' if this gamemode is retired for the player, 'P' if they were higher on it before (peak above current tier; the tag then shows the peak tier), else 0.
     * Peak equal to the current tier gives no marker.
     * Retired wins over peak.
     */
    public char markFor(String gm) {
        if (gm == null) return 0;
        if (Boolean.TRUE.equals(tiersRetired == null ? null : tiersRetired.get(gm))) return 'R'; // per gamemode only, not the player-level flag
        String cur = tiers.get(gm);
        String peak = peakTiers == null ? null : peakTiers.get(gm);
        if (cur != null && peak != null && TierColors.isTier(peak)
                && TierColors.tierPoints(peak) > TierColors.tierPoints(cur)) return 'P';
        return 0;
    }

    public int rankPoints() {
        if (points > 0) return points;
        int total = 0;
        for (Map.Entry<String, String> e : tiers.entrySet()) {
            int cur = TierColors.tierPoints(e.getValue());
            int pk = TierColors.tierPoints(peakTiers.get(e.getKey()));
            total += Math.max(cur, pk);
        }
        return total;
    }

    public String rank() {
        return TierColors.rankFor(rankPoints());
    }
}
