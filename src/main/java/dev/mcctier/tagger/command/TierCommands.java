package dev.mcctier.tagger.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.mcctier.tagger.Config;
import dev.mcctier.tagger.MCCTierTagger;
import dev.mcctier.tagger.NameColors;
import dev.mcctier.tagger.PlayerEntry;
import dev.mcctier.tagger.TierColors;
import dev.mcctier.tagger.TierData;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class TierCommands {
    private TierCommands() {}

    private static final String P = "§9[MCCTier] §7";

    private static SuggestionProvider<FabricClientCommandSource> suggestList(java.util.function.Supplier<List<String>> values) {
        return (ctx, builder) -> {
            String rem = builder.getRemainingLowerCase();
            for (String s : values.get()) {
                if (s.toLowerCase(Locale.ROOT).startsWith(rem)) builder.suggest(s);
            }
            return builder.buildFuture();
        };
    }

    private static void msg(FabricClientCommandSource src, String text) {
        src.sendFeedback(Component.literal(text));
    }

    public static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            LiteralArgumentBuilder<FabricClientCommandSource> root = ClientCommands.literal("mctier")
                    .executes(ctx -> {
                        help(ctx.getSource());
                        return 1;
                    });

            root.then(ClientCommands.literal("help").executes(ctx -> {
                help(ctx.getSource());
                return 1;
            }));

            root.then(ClientCommands.literal("status").executes(ctx -> {
                Config c = Config.get();
                FabricClientCommandSource s = ctx.getSource();
                msg(s, P + "Players loaded: §f" + TierData.list().size() + "§7 | URL: §f" + c.apiUrl);
                msg(s, P + "Nametags: " + onOff(c.tagsEnabled) + "§7 | Chat: " + onOff(c.chatTagsEnabled)
                        + "§7 | Icons: " + onOff(c.showIcons) + "§7 | Name colors: " + onOff(c.nameColorsEnabled) + "§7 (" + NameColors.count() + ")§7 | Self: " + onOff(c.selfEnabled) + "§7 | Mode: §f" + c.displayMode + "§7 | Min: §f" + c.minTier);
                return 1;
            }));

            root.then(ClientCommands.literal("search")
                    .then(ClientCommands.argument("name", StringArgumentType.greedyString())
                            .suggests(suggestList(() -> new ArrayList<>(TierData.suggestions(""))) )
                            .executes(ctx -> {
                                String name = StringArgumentType.getString(ctx, "name");
                                List<PlayerEntry> hits = TierData.search(name, 10);
                                FabricClientCommandSource src = ctx.getSource();
                                if (hits.isEmpty()) {
                                    msg(src, "§e[MCCTier] §7No players matching §f" + name + "§7.");
                                    return 0;
                                }
                                msg(src, P + "Results for §f" + name + "§7:");
                                for (PlayerEntry p : hits) src.sendFeedback(playerLine(p));
                                return 1;
                            })));

            root.then(ClientCommands.literal("set")
                    .then(ClientCommands.argument("gamemode", StringArgumentType.word())
                            .suggests(suggestList(() -> new ArrayList<>(TierColors.GAMEMODES.keySet())))
                            .then(ClientCommands.argument("tier", StringArgumentType.word())
                                    .suggests(suggestList(() -> List.of(TierColors.BASE_TIERS)))
                                    .executes(ctx -> {
                                        String gm = StringArgumentType.getString(ctx, "gamemode").toLowerCase(Locale.ROOT);
                                        String tier = StringArgumentType.getString(ctx, "tier").toUpperCase(Locale.ROOT);
                                        FabricClientCommandSource src = ctx.getSource();
                                        if (!TierColors.GAMEMODES.containsKey(gm)) {
                                            msg(src, "§c[MCCTier] §7Unknown gamemode §f" + gm);
                                            return 0;
                                        }
                                        if (!TierColors.isTier(tier)) {
                                            msg(src, "§c[MCCTier] §7Unknown tier §f" + tier);
                                            return 0;
                                        }
                                        Config cfg = Config.get();
                                        cfg.selfGamemode = gm;
                                        cfg.selfTier = TierColors.baseTier(tier);
                                        cfg.selfEnabled = true;
                                        cfg.save();
                                        msg(src, "§a[MCCTier] §7You are now seen as §f" + TierColors.gamemodeName(gm) + " " + cfg.selfTier);
                                        return 1;
                                    }))));

            root.then(toggle("self", v -> { Config c = Config.get(); c.selfEnabled = v; c.save(); }));
            root.then(toggle("tags", v -> { Config c = Config.get(); c.tagsEnabled = v; c.save(); }));
            root.then(toggle("chat", v -> { Config c = Config.get(); c.chatTagsEnabled = v; c.save(); }));
            root.then(toggle("region", v -> { Config c = Config.get(); c.showRegion = v; c.save(); }));
            root.then(toggle("icons", v -> { Config c = Config.get(); c.showIcons = v; c.save(); }));
            root.then(toggle("namecolors", v -> { Config c = Config.get(); c.nameColorsEnabled = v; c.save(); }));
            root.then(ClientCommands.literal("gui").executes(ctx -> {
                MCCTierTagger.requestOpenGui();
                return 1;
            }));
            root.then(toggle("marks", v -> { Config c = Config.get(); c.showMarks = v; c.save(); }));
            root.then(toggle("gamemode", v -> { Config c = Config.get(); c.showGamemode = v; c.save(); }));

            root.then(ClientCommands.literal("mode")
                    .then(ClientCommands.argument("gamemode", StringArgumentType.word())
                            .suggests(suggestList(() -> {
                                List<String> l = new ArrayList<>();
                                l.add("best");
                                l.addAll(TierColors.GAMEMODES.keySet());
                                return l;
                            }))
                            .executes(ctx -> {
                                String gm = StringArgumentType.getString(ctx, "gamemode").toLowerCase(Locale.ROOT);
                                if (!gm.equals("best") && !TierColors.GAMEMODES.containsKey(gm)) {
                                    msg(ctx.getSource(), "§c[MCCTier] §7Unknown gamemode §f" + gm);
                                    return 0;
                                }
                                Config c = Config.get();
                                c.displayMode = gm;
                                c.save();
                                msg(ctx.getSource(), "§a[MCCTier] §7Nametags now show: §f" + gm);
                                return 1;
                            })));

            root.then(ClientCommands.literal("min")
                    .then(ClientCommands.argument("tier", StringArgumentType.word())
                            .suggests(suggestList(() -> {
                                List<String> l = new ArrayList<>();
                                l.add("NONE");
                                l.addAll(List.of(TierColors.BASE_TIERS));
                                return l;
                            }))
                            .executes(ctx -> {
                                String t = StringArgumentType.getString(ctx, "tier").toUpperCase(Locale.ROOT);
                                if (!t.equals("NONE") && !TierColors.isTier(t)) {
                                    msg(ctx.getSource(), "§c[MCCTier] §7Unknown tier §f" + t);
                                    return 0;
                                }
                                Config c = Config.get();
                                c.minTier = t;
                                c.save();
                                msg(ctx.getSource(), "§a[MCCTier] §7Minimum tier shown: §f" + t);
                                return 1;
                            })));

            root.then(ClientCommands.literal("url")
                    .then(ClientCommands.argument("url", StringArgumentType.greedyString())
                            .executes(ctx -> {
                                Config c = Config.get();
                                c.apiUrl = StringArgumentType.getString(ctx, "url").trim();
                                c.save();
                                msg(ctx.getSource(), "§a[MCCTier] §7API URL saved. Use §f/mctier fetch§7 to load it now.");
                                return 1;
                            })));

            root.then(ClientCommands.literal("fetch").executes(ctx -> {
                FabricClientCommandSource src = ctx.getSource();
                NameColors.fetchAsync();
                TierData.fetchAsync(line -> Minecraft.getInstance().execute(() -> msg(src, line)));
                return 1;
            }));

            root.then(ClientCommands.literal("reload").executes(ctx -> {
                TierData.reload();
                msg(ctx.getSource(), "§a[MCCTier] §7Reloaded §f" + TierData.list().size() + "§7 players from tierlist.json.");
                return 1;
            }));

            dispatcher.register(root);
        });
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> toggle(String name, java.util.function.Consumer<Boolean> setter) {
        return ClientCommands.literal(name)
                .then(ClientCommands.literal("on").executes(ctx -> {
                    setter.accept(true);
                    msg(ctx.getSource(), "§a[MCCTier] §f" + name + " §aon");
                    return 1;
                }))
                .then(ClientCommands.literal("off").executes(ctx -> {
                    setter.accept(false);
                    msg(ctx.getSource(), "§a[MCCTier] §f" + name + " §coff");
                    return 1;
                }));
    }

    private static String onOff(boolean v) {
        return v ? "§aon" : "§coff";
    }

    private static void help(FabricClientCommandSource src) {
        msg(src, P + "Commands:");
        msg(src, " §f/mctier gui§7 - open the menu (also the §fB§7 key)");
        msg(src, " §f/mctier search <name>§7 - look up a player");
        msg(src, " §f/mctier set <gamemode> <tier>§7 - the tier you want to be seen as (§f/mctier self on|off§7)");
        msg(src, " §f/mctier tags|chat|icons|namecolors|region|gamemode|marks on|off§7 - toggle parts of the tag");
        msg(src, " §f/mctier mode <best|pot|sword|...>§7 - which gamemode nametags show");
        msg(src, " §f/mctier min <NONE|HT1..LT5>§7 - hide tags below a tier");
        msg(src, " §f/mctier fetch§7 / §f/mctier reload§7 / §f/mctier status§7 / §f/mctier url <url>");
    }

    /** One formatted search-result line. */
    public static MutableComponent playerLine(PlayerEntry p) {
        MutableComponent line = Component.literal(" " + p.name).withStyle(s -> s.withColor(TierColors.regionColor(p.region)));
        line.append(Component.literal("  " + p.rankPoints() + " pts").withStyle(s -> s.withColor(TierColors.TEXT_MUTED)));
        line.append(Component.literal("  " + TierColors.rankName(p.rank())).withStyle(s -> s.withColor(TierColors.rankColor(p.rank()))));
        for (var e : p.tiers.entrySet()) {
            String tier = e.getValue();
            line.append(Component.literal("  " + TierColors.gamemodeName(e.getKey()) + " ").withStyle(s -> s.withColor(TierColors.TEXT_MUTED)));
            line.append(Component.literal(tier).withStyle(s -> s.withColor(TierColors.tierColor(tier))));
        }
        return line;
    }
}
