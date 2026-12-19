# Aether: Reforged · 天境：重置

A Minecraft add-on for The Aether that redesigns the original three dungeons and adds the Diamond Acropolis and Astral Lunaris. It also improves performance and removes The Aether’s penalties for gear from other mods and vanilla Minecraft.

天境的附属模组，重做青铜、白银与黄金地牢及首领战，新增钻石地牢「星月浮空卫城」与传奇月灵。模组还优化场地加载与粒子开销，取消天境对非天境武器、护甲及工具的削弱。

| Minecraft | Loader | JDK | Source |
| --- | --- | --- | --- |
| 1.21.1 | NeoForge | 21 | [main](https://github.com/lingmu0/Aether-Reforged/tree/main) |
| 1.20.1 | Forge | 17 | [codex/forge-1.20.1](https://github.com/lingmu0/Aether-Reforged/tree/codex/forge-1.20.1) |

## Playing

Install matching versions of this mod, The Aether, Curios and GeckoLib on both client and server. Look for the redesigned dungeons in newly generated chunks.

- **Legendary Slider** — Memorize the safe tiles, break the shield by defeating the smaller Sliders, and use direct pickaxe hits for bonus damage.
- **Legendary Valkyrie Queen** — Face three pairs of guards before challenging the Queen to a duel.
- **Legendary Sun Spirit** — Defeat the Acolyte and descend through the hidden pit into the Solar Sanctum.
- **Astral Lunaris** — Visit the Diamond Acropolis at night on a non-Peaceful difficulty. Complete the mirror puzzle, defeat the sentinel and clear the pool trial. Enter the Astral Rift to face the boss in the Lunar Expanse.

在天境新生成的区块中寻找星月浮空卫城。非和平难度下，等白昼光幕在夜间消散后，解开西翼星镜、击败东翼哨卫并完成北枢镜池的两波试炼。点亮三座星枢后，从圣殿的苍月星隙进入苍月镜海。击败苍夜星主，用掉落的钻石地牢钥匙打开宝箱。

[English guide](https://github.com/lingmu0/Aether-Reforged/blob/main/docs/publishing/CurseForge-en.md) · [中文介绍](https://github.com/lingmu0/Aether-Reforged/blob/main/docs/publishing/MCWiki-zh_CN.md) · [战斗配置](战斗配置.md)

## Building

Use JDK 17. This Forge 1.20.1 project uses local dependencies. Place the following files under `libs/` before building. These third-party JARs are excluded from Git.

- `aether-1.20.1-1.5.2.jar`
- `geckolib-4.8.4.jar`
- `mclib-20.jar`
- `mixinextras-common.jar`
- `nitrogen-1.0.12.jar`
- `patchouli-1.20.1-84.1-forge.jar` (compile only)

Run `./gradlew build` on Linux or macOS, or `.\gradlew.bat build` on Windows. The build runs the verification suite and writes the mod JAR to `build/libs/`.

## License

All rights reserved. Third-party assets remain the property of their respective owners.
