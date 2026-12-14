package net.xuwu.aetherreforged.worldgen.sanctum;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.Level;

public final class SolarEntryTest {
    public static void verify() {
        var data = new SolarSanctumManager.SanctumSavedData();
        var pit = new BlockPos(-1066, 69, 205);
        var fresh = pit.east(256);
        var dim = ResourceKey.<Level>create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("aether", "the_aether"));
        var other = ResourceKey.<Level>create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("test", "elsewhere"));
        var slot = data.getOrCreateSlot(dim, pit, pit.above());
        if (slot.sealed()) throw new AssertionError("Fresh pit sealed");
        slot.defeated = true;
        var tag = data.save(new CompoundTag(), null);
        var loaded = SolarSanctumManager.SanctumSavedData.load(tag, null);
        var cleared = loaded.getOrCreateSlot(dim, pit, pit.above());
        if (!cleared.sealed() || loaded.getOrCreateSlot(dim, fresh, fresh.above()).sealed()
                || loaded.getOrCreateSlot(other, pit, pit.above()).sealed())
            throw new AssertionError("Completion must persist per dungeon");
        cleared.beginRematch();
        if (cleared.sealed()) throw new AssertionError("Rematch did not reopen");
    }
}
