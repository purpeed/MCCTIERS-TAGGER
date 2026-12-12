# MCCTier Tagger (Fabric, Minecraft 26.2)

Client-side Fabric mod that shows MCCTIERS tiers in game:

- **Nametags** - `Pot HT1 | Name` above every ranked player (tier colored like the website chips)
- **Chat** - a colored `[HT1]` chip in front of messages from ranked players
- **Live data** - loads the tierlist from `https://mcctiers.us.ci/api/mod/data` on startup and every 10 minutes (no setup)

## Install
1. Fabric Loader 0.19.3+ for Minecraft **26.2** and **Fabric API 0.156.0+26.2** (Java 25).
2. Put `mcctier-tagger-1.0.0.jar` in `mods/`.

## Commands
| Command | Effect |
| --- | --- |
| `/mctier status` | players loaded, URL, toggles |
| `/mctier search <name>` | look up a player |
| `/mctier fetch` / `reload` | download the list now / reload the cached file |
| `/mctier gui` | open the menu (also **B**) |
| `/mctier tags\|chat\|icons\|namecolors\|region\|gamemode\|marks on\|off` | toggle parts of the tag (`marks` = the (R) retired / (P) peak marker) |
| `/mctier mode <best\|pot\|sword\|...>` | which gamemode the nametag shows |
| `/mctier min <NONE\|HT1..LT5>` | hide tags below a tier |
| `/mctier set <gamemode> <tier>` + `/mctier self on\|off` | the tier you want to be seen as (client-side) |
| `/mctier url <url>` | change the API URL |

Config: `config/mcctier-tagger/config.json`. Cached list: `config/mcctier-tagger/tierlist.json`.

## Build
Double-click **build.bat**. It downloads JDK 25 and Gradle 9.5.1 into `.tools/` if you don't have them, builds, and puts the jar in `dist/`.

## 26.2 port notes
- 26.x is unobfuscated: Loom plugin `net.fabricmc.fabric-loom`, no mappings, Mojang names, Java 25.
- Tags are drawn through the vanilla nametag (mixin on `Player#getDisplayName`), not custom world rendering.
- v1.2.0 adds back: gamemode icons (bitmap font -> `textures/gui/icons/gm_*.png`), website name colors (`/api/name-colors`, solid/gradient/rainbow/flow) and the menu (**B** key or `/mctier gui`), all built without custom render code.
