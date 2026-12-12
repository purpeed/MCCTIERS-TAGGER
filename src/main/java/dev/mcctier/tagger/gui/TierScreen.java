package dev.mcctier.tagger.gui;

import dev.mcctier.tagger.Config;
import dev.mcctier.tagger.NameColors;
import dev.mcctier.tagger.PlayerEntry;
import dev.mcctier.tagger.TierColors;
import dev.mcctier.tagger.TierData;
import dev.mcctier.tagger.TierTags;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Settings + player search menu (B by default, or /mctier gui).
 * Built only from stock widgets (Button, EditBox, StringWidget) so it does not draw anything itself.
 */
public class TierScreen extends Screen {
    private static String lastQuery = "";

    private final List<Button> resultButtons = new ArrayList<>();
    private final List<PlayerEntry> shown = new ArrayList<>();
    private int tickCount = 0;
    private EditBox search;
    private int rows;

    private final Screen parent;

    public TierScreen() {
        this(null);
    }

    /** {@code parent} is reopened when the menu is closed (e.g. the Options screen). */
    public TierScreen(Screen parent) {
        super(Component.literal("MCCTier Tagger"));
        this.parent = parent;
    }

    @Override
    public void onClose() {
        if (parent != null) ScreenUtil.open(parent);
        else super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static Component state(String label, boolean on) {
        return Component.literal(label + ": " + (on ? "\u00A7aON" : "\u00A7cOFF"));
    }

    private Button toggle(int x, int y, int w, String label, BooleanSupplier get, Consumer<Boolean> set) {
        return Button.builder(state(label, get.getAsBoolean()), b -> {
            boolean v = !get.getAsBoolean();
            set.accept(v);
            Config.get().save();
            b.setMessage(state(label, v));
            refreshResults(); // icons / name colors change how results look
        }).bounds(x, y, w, 20).build();
    }

    @Override
    protected void init() {
        Config cfg = Config.get();
        int cx = this.width / 2;
        int colW = 152;
        int lx = cx - colW - 4, rx = cx + 4;
        int y0 = 30, step = 22;

        this.addRenderableWidget(new StringWidget(0, 12, this.width, 12,
                Component.literal("MCCTier Tagger  \u00A77(" + TierData.list().size() + " players, "
                        + NameColors.count() + " name colors)"), this.font));

        this.addRenderableWidget(toggle(lx, y0, colW, "Nametags", () -> cfg.tagsEnabled, v -> cfg.tagsEnabled = v));
        this.addRenderableWidget(toggle(rx, y0, colW, "Chat tags", () -> cfg.chatTagsEnabled, v -> cfg.chatTagsEnabled = v));
        this.addRenderableWidget(toggle(lx, y0 + step, colW, "Gamemode icons", () -> cfg.showIcons, v -> cfg.showIcons = v));
        this.addRenderableWidget(toggle(rx, y0 + step, colW, "Name colors", () -> cfg.nameColorsEnabled, v -> cfg.nameColorsEnabled = v));
        this.addRenderableWidget(toggle(lx, y0 + step * 2, colW, "Gamemode name", () -> cfg.showGamemode, v -> cfg.showGamemode = v));
        this.addRenderableWidget(toggle(rx, y0 + step * 2, colW, "Region", () -> cfg.showRegion, v -> cfg.showRegion = v));
        this.addRenderableWidget(toggle(lx, y0 + step * 3, colW, "Tag myself", () -> cfg.showSelf, v -> cfg.showSelf = v));

        List<String> modes = new ArrayList<>();
        modes.add("best");
        modes.addAll(TierColors.GAMEMODES.keySet());
        this.addRenderableWidget(Button.builder(Component.literal("Shows: " + cfg.displayMode), b -> {
            int i = modes.indexOf(cfg.displayMode.toLowerCase());
            cfg.displayMode = modes.get((i + 1) % modes.size());
            cfg.save();
            b.setMessage(Component.literal("Shows: " + cfg.displayMode));
        }).bounds(rx, y0 + step * 3, colW, 20).build());

        List<String> mins = new ArrayList<>();
        mins.add("NONE");
        mins.addAll(List.of(TierColors.BASE_TIERS));
        this.addRenderableWidget(Button.builder(Component.literal("Hide below: " + cfg.minTier), b -> {
            int i = mins.indexOf(cfg.minTier.toUpperCase());
            cfg.minTier = mins.get((i + 1) % mins.size());
            cfg.save();
            b.setMessage(Component.literal("Hide below: " + cfg.minTier));
        }).bounds(lx, y0 + step * 4, colW, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Refresh data"), b -> {
            b.setMessage(Component.literal("Refreshing..."));
            NameColors.fetchAsync();
            TierData.fetchAsync(line -> Minecraft.getInstance().execute(() -> {
                b.setMessage(Component.literal("Refresh data"));
                refreshResults();
            }));
        }).bounds(rx, y0 + step * 4, colW, 20).build());

        // search box + live results (top ranked players when empty)
        int sy = y0 + step * 5 + 8;
        this.search = new EditBox(this.font, cx - colW - 4, sy, colW * 2 + 8, 18, Component.literal("Search"));
        this.search.setMaxLength(32);
        this.search.setHint(Component.literal("Search a player..."));
        this.search.setValue(lastQuery);
        this.search.setResponder(q -> { lastQuery = q; refreshResults(); });
        this.addRenderableWidget(this.search);
        this.setInitialFocus(this.search);

        int ly = sy + 24;
        int doneY = this.height - 26;
        this.rows = Math.max(0, Math.min(6, (doneY - 6 - ly) / 15));
        resultButtons.clear();
        for (int i = 0; i < rows; i++) {
            final int idx = i;
            Button b = Button.builder(Component.empty(), btn -> {
                if (idx < shown.size()) ScreenUtil.open(new PlayerScreen(this, shown.get(idx)));
            }).bounds(cx - colW - 4, ly + i * 15, colW * 2 + 8, 14).build();
            resultButtons.add(b);
            this.addRenderableWidget(b);
        }

        this.addRenderableWidget(Button.builder(Component.literal("Done"), b -> this.onClose())
                .bounds(cx - 50, doneY, 100, 20).build());
        refreshResults();
    }

    private void refreshResults() {
        if (resultButtons.isEmpty()) return;
        shown.clear();
        shown.addAll(TierData.search(lastQuery, resultButtons.size()));
        for (int i = 0; i < resultButtons.size(); i++) {
            Button b = resultButtons.get(i);
            boolean has = i < shown.size();
            b.visible = has;
            b.active = has;
            b.setMessage(has ? TierTags.summary(shown.get(i)) : Component.empty());
        }
    }

    /** Keeps animated names and glows live in the list. */
    @Override
    public void tick() {
        super.tick();
        if (++tickCount % 2 == 0 && NameColors.count() > 0) refreshResults();
    }
}
