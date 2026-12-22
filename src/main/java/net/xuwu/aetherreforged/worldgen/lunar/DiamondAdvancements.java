package net.xuwu.aetherreforged.worldgen.lunar;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.worldgen.structure.DiamondCityPlan;

/** Progress belongs to actual trial and encounter transitions, never an arbitrary summoned mob. */
public enum DiamondAdvancements {
    WEST("west"), EAST("east"), NORTH("north"), OPEN("open"),
    EXPANSE("lunar_expanse"), VICTORY("astral_lunaris"), REMATCH("rematch");

    private final ResourceLocation id;

    DiamondAdvancements(String path) {
        id = ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "diamond_dungeon/" + path);
    }

    public void award(ServerPlayer player) {
        if (player.isSpectator()) return;
        var advancement = player.serverLevel().getServer().getAdvancements().getAdvancement(id);
        if (advancement != null) player.getAdvancements().award(advancement, "complete");
    }

    static boolean inside(BlockPos origin, BlockPos pos) {
        int x = pos.getX() - origin.getX(), y = pos.getY() - origin.getY(), z = pos.getZ() - origin.getZ();
        return x >= DiamondCityPlan.MIN_X && x <= DiamondCityPlan.MAX_X
                && z >= DiamondCityPlan.MIN_Z && z <= DiamondCityPlan.MAX_Z
                && y >= DiamondCityPlan.MIN_Y && y <= DiamondCityPlan.MAX_Y;
    }

    static void trial(ServerLevel level, BlockPos origin, int gained, boolean opened) {
        for (ServerPlayer player : level.players()) {
            if (!inside(origin, player.blockPosition())) continue;
            if ((gained & 1) != 0) WEST.award(player);
            if ((gained & 2) != 0) EAST.award(player);
            if ((gained & 4) != 0) NORTH.award(player);
            if (opened) OPEN.award(player);
        }
    }
}
