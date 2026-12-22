# Aether: Reforged · 天境：重置

A Minecraft add-on for The Aether that redesigns the original three dungeons and adds the Diamond Dungeon and Astral Lunaris. It also improves performance and removes The Aether’s penalties for gear from other mods and vanilla Minecraft.

天境的附属模组，重做青铜、白银与黄金地牢及首领战，新增钻石地牢与传奇月灵。模组还优化场地加载与粒子开销，取消天境对非天境武器、护甲及工具的削弱。

| Minecraft | Loader | JDK | Source |
| --- | --- | --- | --- |
| 1.21.1 | NeoForge | 21 | [main](https://github.com/lingmu0/Aether-Reforged/tree/main) |
| 1.20.1 | Forge | 17 | [codex/forge-1.20.1](https://github.com/lingmu0/Aether-Reforged/tree/codex/forge-1.20.1) |

## Playing

Install matching versions of this mod, The Aether, Curios and GeckoLib on both client and server. Look for the redesigned dungeons in newly generated chunks.

- **Legendary Slider** — Memorize the safe tiles, break the shield by defeating the smaller Sliders, and use direct pickaxe hits for bonus damage.
- **Legendary Valkyrie Queen** — Face three pairs of guards before challenging the Queen to a duel.
- **Legendary Sun Spirit** — Defeat the Acolyte and descend through the hidden pit into the Solar Sanctum.
- **Astral Lunaris** — Visit the Diamond Dungeon at night on a non-Peaceful difficulty. Complete the mirror puzzle, defeat the sentinel and clear the pool trial. Enter the Astral Rift to face the boss in the Lunar Expanse.

在天境新生成的区块中寻找钻石地牢。非和平难度下，等白昼光幕在夜间消散后，解开西翼星镜、击败东翼哨卫并完成北枢镜池的两波试炼。点亮三座星枢后，从圣殿的苍月星隙进入苍月镜海。击败苍夜星主，用掉落的钻石地牢钥匙打开宝箱。

[English guide](https://github.com/lingmu0/Aether-Reforged/blob/main/docs/publishing/CurseForge-en.md) · [中文介绍](https://github.com/lingmu0/Aether-Reforged/blob/main/docs/publishing/MCWiki-zh_CN.md) · [战斗配置](战斗配置.md)

## 地牢与冲刺 / Dungeon and dash settings

`config/aether_reforged-dungeons.toml`

```toml
bronze = true
silver = true
gold = true
```

设为 `false` 可让对应地牢使用天境原版结构和首领。重启后生效，已生成的房间和首领会保留。钻石地牢的定位命令为 `/locate structure aether_reforged:diamond_dungeon`。

Set a tier to `false` and restart to keep the original Aether structure and boss. Existing rooms and bosses remain in place. Use `/locate structure aether_reforged:diamond_dungeon` to find the Diamond Dungeon.

曦翼护符由武神圣羽、两枚恒星余烬和一块神炼重力晶矿无序合成。佩戴在护符栏，按 C 沿移动方向冲刺，静止时向前冲。空中或使用物品时也能冲刺。按键可在控制菜单修改。

Craft the Dawnwing Charm with one Valkyrie Plume, two Solar Embers and one Enchanted Gravitite. Equip it in a charm slot. Press C to dash in the movement direction or forward when still. This also works in midair and while using items. Rebind it in Controls.

`config/aether_reforged-common.toml`

```toml
[dash]
maxCharges = 2
distance = 3.0
invulnerableTicks = 0
cooldownTicks = 80
hudRight = 12
hudBottom = 38
```

冲刺距离按格计算，额外无敌时间和单次充能冷却按游戏刻计算。右侧和底部偏移按界面像素计算。联机时服务端控制冲刺参数，客户端控制界面位置。

Distance is in blocks. Extra invulnerability and recharge per charge are in ticks. The server controls gameplay. HUD offsets are measured in GUI pixels from the right and bottom edges on each client.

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
