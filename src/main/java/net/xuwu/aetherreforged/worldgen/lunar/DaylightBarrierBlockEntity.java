package net.xuwu.aetherreforged.worldgen.lunar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.xuwu.aetherreforged.core.ModRegistries;

import javax.annotation.Nullable;

/**
 * Anchor BlockEntity for the colossal city-wide Daylight Barrier Dome shrouding a Diamond Acropolis.
 * Stores the shared canonical city dome center in NBT and syncs it to clients so approaching from
 * any side of the floating city immediately renders and enforces ONE unified radiant barrier dome.
 */
public class DaylightBarrierBlockEntity extends BlockEntity {
    private StarCircuit view = StarCircuit.SEALED;
    StarCircuit view() { return view; }

    void sync(StarCircuit state) {
        if (view.equals(state)) return;
        view = state;
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    private boolean domeAnchor = false;
    private BlockPos domeCenter = BlockPos.ZERO;

    private boolean registeredInManager = false;
    @Nullable
    private Level registeredLevel = null;
    @Nullable
    private BlockPos registeredCenter = null;

    public DaylightBarrierBlockEntity(BlockPos pos, BlockState state) {
        super(ModRegistries.DAYLIGHT_BARRIER_BE.get(), pos, state);
    }

    public boolean isDomeAnchor() {
        return domeAnchor;
    }

    public BlockPos getDomeCenter() {
        return domeCenter;
    }

    public void configureDomeAnchor(BlockPos center) {
        unregisterFromManager();
        this.domeAnchor = true;
        this.domeCenter = center.immutable();
        setChanged();
        registerInManager();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        // Seed the first client chunk packet from SavedData, before the next periodic sync.
        if (domeAnchor && level instanceof ServerLevel server) {
            view = StarTrials.view(server, domeCenter.subtract(StarCircuit.DOME));
        }
        registerInManager();
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        unregisterFromManager();
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        unregisterFromManager();
    }

    private void registerInManager() {
        if (!domeAnchor || level == null || registeredInManager) return;
        DaylightDomeManager.registerAnchor(level, domeCenter);
        registeredInManager = true;
        registeredLevel = level;
        registeredCenter = domeCenter;
    }

    private void unregisterFromManager() {
        if (!registeredInManager) return;
        if (registeredLevel != null && registeredCenter != null) {
            DaylightDomeManager.unregisterAnchor(registeredLevel, registeredCenter);
        }
        registeredInManager = false;
        registeredLevel = null;
        registeredCenter = null;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("DomeAnchor", domeAnchor);
        if (domeAnchor) {
            tag.putInt("DomeCX", domeCenter.getX());
            tag.putInt("DomeCY", domeCenter.getY());
            tag.putInt("DomeCZ", domeCenter.getZ());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Circuit")) view = StarTrials.readView(tag.getCompound("Circuit"));
        if (registeredInManager && domeAnchor && tag.getBoolean("DomeAnchor")
                && domeCenter.equals(new BlockPos(tag.getInt("DomeCX"), tag.getInt("DomeCY"), tag.getInt("DomeCZ")))) return;
        unregisterFromManager();
        domeAnchor = tag.getBoolean("DomeAnchor");
        if (domeAnchor) {
            domeCenter = new BlockPos(tag.getInt("DomeCX"), tag.getInt("DomeCY"), tag.getInt("DomeCZ"));
        } else {
            domeCenter = worldPosition;
        }
        if (level != null) {
            registerInManager();
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        saveAdditional(tag, registries);
        tag.put("Circuit", StarTrials.writeView(view));
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
