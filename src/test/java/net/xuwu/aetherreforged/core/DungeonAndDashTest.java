package net.xuwu.aetherreforged.core;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.xuwu.aetherreforged.combat.DashMeter;
import net.xuwu.aetherreforged.worldgen.structure.DiamondDungeonSave;

import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;

public final class DungeonAndDashTest {
    private DungeonAndDashTest() {}

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void verify() throws IOException {
        var file = Files.createTempFile("reforged-dungeons-", ".toml");
        try {
            DungeonOptions.read(file);
            var defaults = Files.readString(file);
            for (var tier : DungeonOptions.values()) check(tier.enabled(), "Disabled by default " + tier);
            for (int mask = 0; mask < 8; mask++) {
                Files.writeString(file, "bronze = " + ((mask & 1) != 0) + "\nsilver = " + ((mask & 2) != 0)
                        + "\ngold = " + ((mask & 4) != 0) + "\n");
                DungeonOptions.read(file);
                for (var tier : DungeonOptions.values()) {
                    check(tier.enabled() == ((mask & 1 << tier.ordinal()) != 0), "Incorrect toggle " + tier);
                }
            }
            Files.writeString(file, defaults);
            DungeonOptions.read(file);
        } finally {
            Files.deleteIfExists(file);
        }
        String old = "aether_reforged:diamond_acropolis";
        String id = "aether_reforged:diamond_dungeon";
        var nbt = new CompoundTag();
        var starts = new CompoundTag();
        var refs = new CompoundTag();
        var start = new CompoundTag();
        var children = new ListTag();
        var child = new CompoundTag();
        child.putString("id", old + "_piece");
        child.putInt("OX", -1793);
        children.add(child);
        start.putString("id", old);
        start.put("Children", children);
        starts.put(old, start);
        refs.putLongArray(old, new long[]{13, -27});
        refs.putLongArray(id, new long[]{12, 13});
        nbt.put("starts", starts);
        nbt.put("References", refs);
        DiamondDungeonSave.upgrade(nbt);
        DiamondDungeonSave.upgrade(nbt);
        check(!starts.contains(old) && starts.getCompound(id).getString("id").equals(id)
                && child.getString("id").equals(id + "_piece") && child.getInt("OX") == -1793,
                "Lost a diamond dungeon start");
        check(!refs.contains(old) && Arrays.equals(refs.getLongArray(id), new long[]{12, 13, -27}),
                "Lost diamond dungeon references");
        var onlyRefs = new CompoundTag();
        onlyRefs.put("References", refs);
        refs.putLongArray(old, new long[]{57});
        DiamondDungeonSave.upgrade(onlyRefs);
        check(Arrays.equals(refs.getLongArray(id), new long[]{12, 13, -27, 57}), "Reference-only chunk");

        check(AetherReforgedConfig.DASH_CHARGES.getDefault() == 2
                && AetherReforgedConfig.DASH_DISTANCE.getDefault() == 3.0
                && AetherReforgedConfig.DASH_COOLDOWN.getDefault() == 80
                && AetherReforgedConfig.DASH_INVULNERABLE.getDefault() == 0, "Dash defaults");
        double distance = 0;
        for (int tick = 0; tick < DashMeter.DURATION; tick++) distance += DashMeter.fraction(tick) * 3;
        check(Math.abs(distance - 3) < 1e-6, "Dash curve drift");
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            check(Math.abs(DashMeter.displacement(x, z, 45, 3).length() - 3) < 1e-4, "Diagonal speed");
        }
        check(DashMeter.displacement(0, 0, 90, 3).x < -2.99 && DashMeter.displacement(1, 0, 0, 3).x > 2.99,
                "Stationary or lateral direction");
        for (int tick = 0; tick <= 160; tick++) {
            int debt = (tick < 8 ? 80 : 160) - tick;
            int ready = tick < 8 ? 1 : tick / 80;
            check(DashMeter.charges(2, 80, debt) == ready, "Wrong dash charges at " + tick);
        }
        System.out.println("Verified eight dungeon selections, legacy starts, references and directional dash recharge");
    }
}
