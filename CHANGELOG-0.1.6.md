# Aether: Reforged 0.1.6

**Forge 1.20.1 · NeoForge 1.21.1**

Changes since 0.1.4

## Boss encounters

- **`/kill` now bypasses boss damage caps and dynamic damage reduction.** Regular combat protections are unchanged.
- Astral Lunaris now enters combat when another mod assigns a valid mob target, even without a nearby survival player. A player walking into range will no longer take priority over that target.
- Astral Lunaris now uses the shared boss damage protections and percentage-based attacks, without ranged damage falloff. Her model changes color in sync with her effects.
- Astral Lunaris falls before cracks spread across the arena. The glass shatters, the moon and water disappear, and the return rift remains. Once everyone has left, use a Rematch Token near the original entrance to reopen it.

## Gear and movement

- Rebalanced Aether weapons, gloves and six armor sets around dungeon progression. Armor pieces grant individual bonuses, so mixed sets work too. Phoenix armor favors health, while Obsidian favors armor and toughness.
- Improved dart, Phoenix Bow and hammer projectile damage. The Seraph Whistle now starts at 8 attack damage and 2 shots per second in the main hand.
- **Dawnwing Charm** grants two dash charges by default. Press **C** to dash in your movement direction, including in midair or while using an item. Craft it with a Valkyrie Plume, two Solar Embers and one Enchanted Gravitite.
- Added dash afterimages and a wing-shaped charge display. Dash distance, charges, invulnerability, cooldown and HUD position are configurable.
- Updated item tooltips and the in-game guide with clearer stats and equipment recommendations.

## Dungeons and compatibility

- After defeating the eastern sentinel, keep all four blast furnaces downstairs burning at once. The eastern seal stays lit when the fires go out. Existing unlocked seals carry over.
- Lighting all three seals permanently removes that dungeon’s daylight barrier. The Moonrift still opens at night.
- Added Diamond Dungeon advancements after the Gold Dungeon milestone and standardized the dungeon name and ID.
- Refined the Valkyrie Queen’s throne room and seating position. The Slider can break blocks on contact. The Sun Altar now drops on the ground with the other loot.
- Reduced clutter from sentinel healing crystals and guardian beams. Optimized terrain generation and dungeon placement.
- The Bronze, Silver and Gold overhauls can be toggled separately in `config/aether_reforged-dungeons.toml`. All three default to enabled.
- **NeoForge 1.21.1** now supports optional Curios integration. If Curios is missing, a notice appears and Accessories remains active.

---

# 天境：重置 0.1.6

**Forge 1.20.1 · NeoForge 1.21.1**

自 0.1.4 以来的更新

## 首领战

- **修复 `/kill` 被首领限伤和动态减伤拦截的问题。** 普通战斗的伤害保护保持不变。
- 其他模组为苍夜星主指定有效的生物仇恨目标后，即使附近没有生存模式玩家，她也会进入战斗。玩家靠近时会保留原有目标。
- 苍夜星主加入限伤、动态减伤和百分比伤害机制，不启用远程伤害衰减。模型变色与技能特效同步。
- 苍夜星主倒地后，裂纹从身体蔓延至整座场地。镜面碎裂，月亮与水面消失，黑暗中只留下返回星隙。全员离开镜海后，可在原入口附近使用再战令重开星隙。

## 装备与冲刺

- 按地牢流程调整天境武器、手套和六套护甲的属性。护甲加成按件生效，支持混搭。凤凰套偏重生命上限，黑曜石套偏重护甲与韧性。
- 提高飞镖、凤凰弓和创世者飞锤的弹体伤害。圣羽鸣镝主手基础攻击为 8，默认每秒发射 2 次。
- 新增**曦翼护符**，默认储存两次冲刺。按 **C** 沿移动方向冲刺，空中和使用物品时也可触发。用一根武神圣羽、两枚恒星余烬和一块神炼重力晶矿无序合成。
- 新增冲刺残影和像素羽翼充能界面。冲刺距离、次数、无敌时间、冷却与界面位置均可配置。
- 优化物品提示的配色与数值显示，在天境全书中补充配装建议。

## 地牢与兼容性

- 击败东翼重甲哨卫后，需让工坊下层的四座高炉同时燃烧。东枢点亮后无需继续供能，旧存档已解锁的进度保留。
- 点亮全部三座星枢后，该地牢的白昼光幕永久消失。苍月星隙仍在夜间开放。
- 新增钻石地牢成就，衔接在「熄灭魔焰」之后。统一钻石地牢的名称和 ID。
- 调整武神女王的王座位置和首领房内饰。滑行魔石可破坏接触到的方块。日轮祭坛改为随其他战利品掉落在地上。
- 缩小哨卫回血晶体，减少模型层数，降低晶体和激光光柱的不透明度。优化地形生成和地牢放置。
- 可在 `config/aether_reforged-dungeons.toml` 中独立开关青铜、白银和黄金地牢重做，默认全部开启。
- **NeoForge 1.21.1** 支持可选的 Curios 兼容。未安装 Curios 时会提示并继续使用 Accessories。
