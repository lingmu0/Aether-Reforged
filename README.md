# Aether: Reforged · 天境：重置

A Minecraft add-on for The Aether that overhauls all three dungeon bosses and their arenas, improves performance, and removes The Aether’s penalties for gear from other mods and vanilla Minecraft.

天境的附属模组，重做青铜、白银与黄金地牢及三大首领战，优化场地加载与粒子开销，取消天境对非天境武器、护甲及工具的削弱。

| Minecraft | Loader | JDK | Source |
| --- | --- | --- | --- |
| 1.21.1 | NeoForge | 21 | [main](https://github.com/lingmu0/Aether-Reforged/tree/main) |
| 1.20.1 | Forge | 17 | [codex/forge-1.20.1](https://github.com/lingmu0/Aether-Reforged/tree/codex/forge-1.20.1) |

## 饰品配置 / Accessory settings

NeoForge 1.21.1 在 `config/aether_reforged-startup.toml` 中默认启用 `useCurios = true`。装有 Curios 时，登录会将天境饰品转入 Curios 栏位或背包。缺少 Curios 时会提示并继续使用 Accessories。设为 `false` 可保留 Accessories 并关闭提示。切换或卸载前先取下饰品，客户端和服务端需采用相同设置并重启。

On NeoForge 1.21.1, `useCurios = true` in `config/aether_reforged-startup.toml` moves Aether accessories to Curios or your inventory on login. If Curios is missing, a notice appears and Accessories stays active. Set it to `false` to keep Accessories silently. Unequip items before switching or removing Curios, then restart both sides with matching settings.

## Playing

Install the matching versions of The Aether and GeckoLib on both client and server. Look for the redesigned dungeons in newly generated chunks.

- **Legendary Slider** — Memorize the safe tiles, break the shield by defeating the smaller Sliders, and use direct pickaxe hits for bonus damage.
- **Legendary Valkyrie Queen** — Face three pairs of guards before challenging the Queen to a duel.
- **Legendary Sun Spirit** — Defeat the Acolyte and descend through the hidden pit into the Solar Sanctum.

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

Use JDK 21. Gradle resolves the NeoForge 1.21.1 dependencies.

Run `./gradlew build` on Linux or macOS, or `.\gradlew.bat build` on Windows. The build runs the verification suite and writes the mod JAR to `build/libs/`.

For the optional Blockbench scripts in `tools/`, set `AETHER_REFORGED_ROOT` to the checkout directory if launching Blockbench from elsewhere.

## License

All rights reserved. Third-party assets remain the property of their respective owners.
