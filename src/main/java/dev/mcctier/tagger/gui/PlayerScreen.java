package dev.mcctier.tagger.gui;

import dev.mcctier.tagger.Config;
import dev.mcctier.tagger.Icons;
import dev.mcctier.tagger.NameColors;
import dev.mcctier.tagger.PlayerEntry;
import dev.mcctier.tagger.TierColors;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** All tiers of one player (opened by tapping a search result). Name color and glow stay live. */
public class PlayerScreen extends Screen {
    private final Screen parent;
    private final PlayerEntry entry;
    private StringWidget nameLine;

    public PlayerScreen(Screen parent, PlayerEntry entry) {
        super(Component.literal(entry.name));
        this.parent = parent;
        this.entry = entry;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        ScreenUtil.open(parent);
    }

    private static MutableComponent muted(String t) {
        return Component.literal(t).withStyle(s -> s.withColor(TierColors.TEXT_MUTED));
    }

    private Component nameComponent() {
        NameColors.Spec nc = Config.get().nameColorsEnabled ? NameColors.find(entry.name) : null;
        return nc != null ? NameColors.paint(entry.name, nc)
                : Component.literal(entry.name).withStyle(s -> s.withColor(TierColors.TEXT_MAIN));
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int w = 300, x = cx - w / 2;

        nameLine = new StringWidget(x, 16, w, 12, nameComponent(), this.font);
        this.addRenderableWidget(nameLine);

        MutableComponent info = Component.empty();
        info.append(Component.literal(TierColors.rankName(entry.rank())).withStyle(s -> s.withColor(TierColors.rankColor(entry.rank()))));
        info.append(muted("  " + entry.rankPoints() + " pts"));
        if (entry.region != null && !entry.region.isBlank()) {
            info.append(Component.literal("  [" + entry.region + "]").withStyle(s -> s.withColor(TierColors.regionColor(entry.region))));
        }
        this.addRenderableWidget(new StringWidget(x, 32, w, 12, info, this.font));

        // every gamemode the player is ranked in, best first
        List<Map.Entry<String, String>> rows = new ArrayList<>(entry.tiers.entrySet());
        rows.sort((a, b) -> TierColors.tierPoints(b.getValue()) - TierColors.tierPoints(a.getValue()));

        int y = 54;
        int maxRows = Math.max(1, (this.height - 26 - 6 - y) / 14);
        for (int i = 0; i < rows.size() && i < maxRows; i++) {
            String gm = rows.get(i).getKey(), tier = rows.get(i).getValue();
            MutableComponent line = Component.empty();
            Component icon = Config.get().showIcons ? Icons.glyph(gm) : null;
            if (icon != null) line.append(icon).append(Component.literal(" "));
            line.append(muted(TierColors.gamemodeName(gm) + "  "));
            line.append(Component.literal(tier).withStyle(s -> s.withColor(TierColors.tierColor(tier))));
            String peak = entry.peakTiers == null ? null : TierColors.baseTier(entry.peakTiers.get(gm));
            if (peak != null && TierColors.tierPoints(peak) > TierColors.tierPoints(tier)) {
                line.append(muted("   peak " + peak));
            }
            if (Boolean.TRUE.equals(entry.tiersRetired == null ? null : entry.tiersRetired.get(gm))) {
                line.append(muted("   retired"));
            }
            this.addRenderableWidget(new StringWidget(x, y + i * 14, w, 12, line, this.font));
        }
        if (rows.isEmpty()) {
            this.addRenderableWidget(new StringWidget(x, y, w, 12, muted("No tiers yet"), this.font));
        }

        this.addRenderableWidget(Button.builder(Component.literal("Back"), b -> this.onClose())
                .bounds(cx - 50, this.height - 26, 100, 20).build());
    }

    /** Keeps an animated name color / glow live. */
    @Override
    public void tick() {
        super.tick();
        if (nameLine != null && NameColors.find(entry.name) != null) nameLine.setMessage(nameComponent());
    }
}
