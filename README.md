# Aether: Reforged · 天境：重置

A Minecraft add-on for The Aether that overhauls all three dungeon bosses and their arenas, improves performance, and removes The Aether’s penalties for gear from other mods and vanilla Minecraft.

天境的附属模组，重做青铜、白银与黄金地牢及三大首领战，优化场地加载与粒子开销，取消天境对非天境武器、护甲及工具的削弱。

| Minecraft | Loader | JDK | Source |
| --- | --- | --- | --- |
| 1.21.1 | NeoForge | 21 | [main](https://github.com/lingmu0/Aether-Reforged/tree/main) |
| 1.20.1 | Forge | 17 | [codex/forge-1.20.1](https://github.com/lingmu0/Aether-Reforged/tree/codex/forge-1.20.1) |

## Playing

Install the matching versions of The Aether and GeckoLib on both client and server. Look for the redesigned dungeons in newly generated chunks.

- **Legendary Slider** — Memorize the safe tiles, break the shield by defeating the smaller Sliders, and use direct pickaxe hits for bonus damage.
- **Legendary Valkyrie Queen** — Face three pairs of guards before challenging the Queen to a duel.
- **Legendary Sun Spirit** — Defeat the Acolyte and descend through the hidden pit into the Solar Sanctum.

[English guide](https://github.com/lingmu0/Aether-Reforged/blob/main/docs/publishing/CurseForge-en.md) · [中文介绍](https://github.com/lingmu0/Aether-Reforged/blob/main/docs/publishing/MCWiki-zh_CN.md) · [战斗配置](战斗配置.md)

## Building

Use JDK 21. Gradle resolves the NeoForge 1.21.1 dependencies.

Run `./gradlew build` on Linux or macOS, or `.\gradlew.bat build` on Windows. The build runs the verification suite and writes the mod JAR to `build/libs/`.

For the optional Blockbench scripts in `tools/`, set `AETHER_REFORGED_ROOT` to the checkout directory if launching Blockbench from elsewhere.

## License

All rights reserved. Third-party assets remain the property of their respective owners.
