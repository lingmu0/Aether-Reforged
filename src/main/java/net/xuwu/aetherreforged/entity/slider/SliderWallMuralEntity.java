package net.xuwu.aetherreforged.entity.slider;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.xuwu.aetherreforged.combat.RemasteredBossEntity;
import net.xuwu.aetherreforged.core.ModRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/** A permanent carved relief whose light follows the Slider in its arena. */
public class SliderWallMuralEntity extends Entity {
    private static final EntityDataAccessor<Float> DATA_FACING_YAW =
            SynchedEntityData.defineId(SliderWallMuralEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_SPIN_DEG =
            SynchedEntityData.defineId(SliderWallMuralEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_SIZE =
            SynchedEntityData.defineId(SliderWallMuralEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_VISUAL_STATE =
            SynchedEntityData.defineId(SliderWallMuralEntity.class, EntityDataSerializers.INT);
    private boolean resolveEncounter = true;
    private boolean backlightsNeedUpdate = true;
    private int activeSliderId;
    @Nullable
    private List<BlockPos> cachedLightPositions;

    public SliderWallMuralEntity(EntityType<? extends SliderWallMuralEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public static SliderWallMuralEntity create(Level level, double x, double y, double z,
                                               float facingYaw, float spinDeg, float size) {
        SliderWallMuralEntity e = new SliderWallMuralEntity(ModRegistries.SLIDER_WALL_MURAL.get(), level);
        e.setPos(x, y, z);
        e.setFacingYaw(facingYaw);
        e.setSpinDeg(spinDeg);
        e.setMuralSize(size);
        return e;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_FACING_YAW, 0.0F);
        builder.define(DATA_SPIN_DEG, 0.0F);
        builder.define(DATA_SIZE, 3.0F);
        builder.define(DATA_VISUAL_STATE, RemasteredSliderEntity.VISUAL_ASLEEP);
    }

    public float getFacingYaw() { return this.entityData.get(DATA_FACING_YAW); }
    public void setFacingYaw(float y) { this.entityData.set(DATA_FACING_YAW, y); }
    public float getSpinDeg() { return this.entityData.get(DATA_SPIN_DEG); }
    public void setSpinDeg(float s) { this.entityData.set(DATA_SPIN_DEG, s); }
    public float getMuralSize() { return this.entityData.get(DATA_SIZE); }
    public void setMuralSize(float sz) { this.entityData.set(DATA_SIZE, sz); }
    public int getVisualState() { return this.entityData.get(DATA_VISUAL_STATE); }

    void setMuralState(ServerLevel level, int sliderId, int state) {
        boolean lit = state != RemasteredSliderEntity.VISUAL_ASLEEP;
        if (!lit && this.activeSliderId != 0 && this.activeSliderId != sliderId) return;
        this.activeSliderId = lit ? sliderId : 0;
        boolean wasLit = this.getVisualState() != RemasteredSliderEntity.VISUAL_ASLEEP;
        this.entityData.set(DATA_VISUAL_STATE, state);
        if (this.backlightsNeedUpdate || wasLit != lit) {
            this.updateBacklights(level, lit);
        }
    }

    @Override
    public void tick() {
        if (!(this.level() instanceof ServerLevel level)) return;
        if (this.resolveEncounter) {
            this.resolveEncounter = false;
            // Murals and the Slider can load in either order, including after a rematch.
            int state = RemasteredSliderEntity.VISUAL_ASLEEP;
            int sliderId = this.activeSliderId;
            for (RemasteredBossEntity<?> loaded : RemasteredBossEntity.getLoadedBosses(level)) {
                if (!(loaded instanceof RemasteredSliderEntity boss) || boss.isRemoved()) continue;
                int bossState = boss.muralState();
                if (bossState != RemasteredSliderEntity.VISUAL_ASLEEP && boss.muralBounds().contains(this.position())) {
                    state = bossState;
                    sliderId = boss.getId();
                    break;
                }
            }
            this.setMuralState(level, sliderId, state);
        } else if (this.backlightsNeedUpdate && this.tickCount % 20 == 0) {
            this.updateBacklights(level, this.getVisualState() != RemasteredSliderEntity.VISUAL_ASLEEP);
        }
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        if (this.getVisualState() != RemasteredSliderEntity.VISUAL_ASLEEP && this.level() instanceof ServerLevel level) {
            this.updateBacklights(level, false);
        }
        this.resolveEncounter = true;
        this.backlightsNeedUpdate = true;
        this.activeSliderId = 0;
        this.cachedLightPositions = null;
        this.entityData.set(DATA_VISUAL_STATE, RemasteredSliderEntity.VISUAL_ASLEEP);
    }

    private void updateBacklights(ServerLevel level, boolean lit) {
        int expected = lit ? 0 : 15;
        int target = lit ? 15 : 0;
        if (this.cachedLightPositions != null) {
            this.backlightsNeedUpdate = false;
            for (BlockPos pos : this.cachedLightPositions) {
                if (level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null) {
                    this.backlightsNeedUpdate = true;
                    continue;
                }
                BlockState block = level.getBlockState(pos);
                if (block.is(Blocks.LIGHT) && block.getValue(LightBlock.LEVEL) == expected) {
                    level.setBlock(pos, block.setValue(LightBlock.LEVEL, target), Block.UPDATE_CLIENTS);
                }
            }
            return;
        }
        // The template embeds up to three vanilla light blocks in the recess behind each relief.
        Direction back = Direction.fromYRot(this.getFacingYaw());
        Direction side = back.getClockWise();
        BlockPos first = this.blockPosition().relative(back).relative(side, -1).below(2);
        BlockPos last = this.blockPosition().relative(back, 3).relative(side);
        this.backlightsNeedUpdate = false;
        List<BlockPos> discovered = new ArrayList<>(3);
        boolean incomplete = false;
        for (BlockPos pos : BlockPos.betweenClosed(first, last)) {
            if (level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null) {
                this.backlightsNeedUpdate = true;
                incomplete = true;
                continue;
            }
            BlockState block = level.getBlockState(pos);
            if (block.is(Blocks.LIGHT)) {
                BlockPos immutable = pos.immutable();
                discovered.add(immutable);
                if (block.getValue(LightBlock.LEVEL) == expected) {
                    level.setBlock(immutable, block.setValue(LightBlock.LEVEL, target), Block.UPDATE_CLIENTS);
                }
            }
        }
        if (!incomplete) {
            this.cachedLightPositions = discovered.isEmpty() ? List.of() : discovered;
        }
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distanceSqr) {
        return distanceSqr < 128.0 * 128.0;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.setFacingYaw(tag.getFloat("FacingYaw"));
        this.setSpinDeg(tag.getFloat("SpinDeg"));
        this.setMuralSize(tag.contains("MuralSize") ? tag.getFloat("MuralSize") : 3.0F);
        // Lighting is derived from the live encounter; older saves may retain Critical after a defeat.
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putFloat("FacingYaw", this.getFacingYaw());
        tag.putFloat("SpinDeg", this.getSpinDeg());
        tag.putFloat("MuralSize", this.getMuralSize());
    }
}
