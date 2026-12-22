package net.xuwu.aetherreforged.mixin.common;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.xuwu.aetherreforged.worldgen.structure.DiamondDungeonSave;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkSerializer.class)
public abstract class DiamondDungeonSaveMixin {
    // The same compound is then passed to unpackStructureReferences.
    @Inject(method = "unpackStructureStart(Lnet/minecraft/world/level/levelgen/structure/pieces/StructurePieceSerializationContext;Lnet/minecraft/nbt/CompoundTag;J)Ljava/util/Map;", at = @At("HEAD"))
    private static void aetherReforged$upgrade(StructurePieceSerializationContext context, CompoundTag structures,
                                             long seed, CallbackInfoReturnable<?> callback) {
        DiamondDungeonSave.upgrade(structures);
    }
}
