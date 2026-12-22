package net.xuwu.aetherreforged.worldgen.structure;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** Upgrade old starts and neighboring chunk references before vanilla resolves registry keys. */
public final class DiamondDungeonSave {
    private static final String OLD = "aether_reforged:diamond_acropolis";
    private static final String ID = "aether_reforged:diamond_dungeon";

    private DiamondDungeonSave() {}

    public static void upgrade(CompoundTag structures) {
        CompoundTag starts = structures.getCompound("starts");
        if (starts.contains(OLD, Tag.TAG_COMPOUND)) {
            CompoundTag start = starts.getCompound(OLD);
            if (OLD.equals(start.getString("id"))) start.putString("id", ID);
            for (Tag child : start.getList("Children", Tag.TAG_COMPOUND)) {
                var piece = (CompoundTag) child;
                if ((OLD + "_piece").equals(piece.getString("id"))) piece.putString("id", ID + "_piece");
            }
            if (!starts.contains(ID)) starts.put(ID, start);
            starts.remove(OLD);
        }
        CompoundTag refs = structures.getCompound("References");
        if (refs.contains(OLD, Tag.TAG_LONG_ARRAY)) {
            if (refs.contains(ID)) {
                refs.putLongArray(ID, java.util.stream.LongStream.concat(
                        java.util.Arrays.stream(refs.getLongArray(ID)),
                        java.util.Arrays.stream(refs.getLongArray(OLD))).distinct().toArray());
            } else {
                refs.put(ID, refs.get(OLD));
            }
            refs.remove(OLD);
        }
    }
}
