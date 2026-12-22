package net.xuwu.aetherreforged.core;

import com.aetherteam.aether.block.miscellaneous.FacingPillarBlock;
import com.aetherteam.aether.item.miscellaneous.DungeonKeyItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.GlassBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.registries.DeferredRegister;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.entity.lunar.AstralLunarisEntity;
import net.xuwu.aetherreforged.entity.lunar.StarGuardian;
import net.xuwu.aetherreforged.worldgen.lunar.StarStationBlock;
import net.xuwu.aetherreforged.worldgen.lunar.TrappedAstralStoneBlock;
import net.xuwu.aetherreforged.entity.lunar.AstralMeteorEntity;
import net.xuwu.aetherreforged.entity.lunar.AstralPrismEntity;
import net.xuwu.aetherreforged.entity.lunar.LunarCrescentWaveEntity;
import net.xuwu.aetherreforged.entity.lunar.LunarMirageEntity;
import net.xuwu.aetherreforged.entity.lunar.LunarOrbEntity;
import net.xuwu.aetherreforged.entity.slider.LittleSliderEntity;
import net.xuwu.aetherreforged.entity.slider.RemasteredSliderEntity;
import net.xuwu.aetherreforged.entity.slider.SliderConstructEntity;
import net.xuwu.aetherreforged.entity.slider.SliderStonePlateEntity;
import net.xuwu.aetherreforged.entity.slider.SliderWallMuralEntity;
import net.xuwu.aetherreforged.entity.sunspirit.FrostSundialCrystalEntity;
import net.xuwu.aetherreforged.entity.sunspirit.LegendarySunSpiritEntity;
import net.xuwu.aetherreforged.entity.sunspirit.RemasteredSunSpiritEntity;
import net.xuwu.aetherreforged.entity.sunspirit.SunConstructEntity;
import net.xuwu.aetherreforged.entity.sunspirit.SunFrostOrbEntity;
import net.xuwu.aetherreforged.entity.sunspirit.SunMeteorEntity;
import net.xuwu.aetherreforged.entity.sunspirit.SunSolarFireballEntity;
import net.xuwu.aetherreforged.entity.valkyrie.RemasteredValkyrieQueenEntity;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieBoomerangLanceEntity;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieFeatherBladeEntity;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieGuardEntity;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieHeavenSpearEntity;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieSeraphCloneEntity;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieThunderOrbEntity;
import net.xuwu.aetherreforged.item.RematchTokenItem;
import net.xuwu.aetherreforged.item.SeraphWhistleItem;
import net.xuwu.aetherreforged.worldgen.lunar.AstralRiftBlock;
import net.xuwu.aetherreforged.worldgen.lunar.AstralRiftBlockEntity;
import net.xuwu.aetherreforged.worldgen.lunar.DaylightBarrierBlock;
import net.xuwu.aetherreforged.worldgen.lunar.DaylightBarrierBlockEntity;
import net.xuwu.aetherreforged.worldgen.lunar.LunarMirrorSurfaceBlock;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarSanctumPortalBlock;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarSanctumPortalBlockEntity;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarSanctumReturnBlock;
import net.xuwu.aetherreforged.worldgen.structure.BronzeSanctumStructure;
import net.xuwu.aetherreforged.worldgen.structure.DiamondAcropolisStructure;
import net.xuwu.aetherreforged.worldgen.structure.SilverAcropolisFacadePiece;
import net.xuwu.aetherreforged.worldgen.structure.SilverAcropolisStructure;
import net.xuwu.aetherreforged.worldgen.structure.SilverGrandThroneHallPiece;
import net.xuwu.aetherreforged.worldgen.structure.SilverThroneRoomPiece;
import net.xuwu.aetherreforged.worldgen.structure.SolarCitadelStructure;

public final class ModRegistries {
    private static final DeferredRegister<net.minecraft.world.effect.MobEffect> EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, AetherReforged.MOD_ID);
    public static final RegistryObject<net.minecraft.world.effect.MobEffect> VALKYRIE_GRACE =
            EFFECTS.register("valkyrie_grace", () -> new net.minecraft.world.effect.MobEffect(
                    net.minecraft.world.effect.MobEffectCategory.BENEFICIAL, 0xffd974) {});

    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, AetherReforged.MOD_ID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, AetherReforged.MOD_ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, AetherReforged.MOD_ID);
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, AetherReforged.MOD_ID);
    public static final DeferredRegister<StructureType<?>> STRUCTURE_TYPES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, AetherReforged.MOD_ID);
    public static final DeferredRegister<StructurePieceType> STRUCTURE_PIECES =
            DeferredRegister.create(Registries.STRUCTURE_PIECE, AetherReforged.MOD_ID);
    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, AetherReforged.MOD_ID);
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(Registries.SOUND_EVENT, AetherReforged.MOD_ID);

    // --- Boss Music ---
    public static final RegistryObject<SoundEvent> MUSIC_SLIDER_PHASE1 =
            SOUND_EVENTS.register("music.slider_phase1", () -> SoundEvent.createVariableRangeEvent(
                    new ResourceLocation(AetherReforged.MOD_ID, "music.slider_phase1")));
    public static final RegistryObject<SoundEvent> MUSIC_SLIDER_PHASE2 =
            SOUND_EVENTS.register("music.slider_phase2", () -> SoundEvent.createVariableRangeEvent(
                    new ResourceLocation(AetherReforged.MOD_ID, "music.slider_phase2")));
    public static final RegistryObject<SoundEvent> MUSIC_VALKYRIE_QUEEN =
            SOUND_EVENTS.register("music.valkyrie_queen", () -> SoundEvent.createVariableRangeEvent(
                    new ResourceLocation(AetherReforged.MOD_ID, "music.valkyrie_queen")));
    public static final RegistryObject<SoundEvent> QUEEN_CHARGE =
            SOUND_EVENTS.register("queen.charge", () -> SoundEvent.createVariableRangeEvent(
                    new ResourceLocation(AetherReforged.MOD_ID, "queen.charge")));
    public static final RegistryObject<SoundEvent> QUEEN_IMPACT =
            SOUND_EVENTS.register("queen.impact", () -> SoundEvent.createVariableRangeEvent(
                    new ResourceLocation(AetherReforged.MOD_ID, "queen.impact")));
    public static final RegistryObject<SoundEvent> MUSIC_SUN_PHASE1 =
            SOUND_EVENTS.register("music.sun_phase1", () -> SoundEvent.createVariableRangeEvent(
                    new ResourceLocation(AetherReforged.MOD_ID, "music.sun_phase1")));
    public static final RegistryObject<SoundEvent> MUSIC_SUN_PHASE2 =
            SOUND_EVENTS.register("music.sun_phase2", () -> SoundEvent.createVariableRangeEvent(
                    new ResourceLocation(AetherReforged.MOD_ID, "music.sun_phase2")));
    public static final RegistryObject<SoundEvent> MUSIC_ASTRAL_LUNARIS =
            SOUND_EVENTS.register("music.astral_lunaris", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "music.astral_lunaris")));

    // --- Blocks & Block Entities ---
    public static final RegistryObject<Block> SOLAR_SANCTUM_PORTAL = BLOCKS.register("solar_sanctum_portal",
            () -> new SolarSanctumPortalBlock(BlockBehaviour.Properties.of()
                    .noCollission()
                    .noOcclusion()
                    .strength(-1.0F, 3600000.0F)
                    .lightLevel(s -> 6)
                    .noLootTable()));

    public static final RegistryObject<Block> SOLAR_SANCTUM_RETURN_PORTAL = BLOCKS.register("solar_sanctum_return_portal",
            () -> new SolarSanctumReturnBlock(BlockBehaviour.Properties.of()
                    .strength(-1.0F, 3600000.0F)
                    .sound(SoundType.STONE)
                    .lightLevel(s -> 15)
                    .noLootTable()));

    // Unbreakable locked Silver Dungeon glass & masonry variants (unlock on Valkyrie Queen defeat)
    public static final RegistryObject<GlassBlock> LOCKED_QUICKSOIL_GLASS = BLOCKS.register("locked_quicksoil_glass",
            () -> new GlassBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.SAND)
                    .instrument(NoteBlockInstrument.HAT)
                    .strength(-1.0F, 3600000.0F)
                    .friction(1.1F)
                    .sound(SoundType.GLASS)
                    .lightLevel(s -> 14)
                    .noOcclusion()
                    .isValidSpawn((s, g, p, e) -> false)
                    .isRedstoneConductor((s, g, p) -> false)
                    .isSuffocating((s, g, p) -> false)
                    .isViewBlocking((s, g, p) -> false)
                    .noLootTable()));

    public static final RegistryObject<RotatedPillarBlock> LOCKED_PILLAR = BLOCKS.register("locked_pillar",
            () -> new RotatedPillarBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .instrument(NoteBlockInstrument.BASEDRUM)
                    .strength(-1.0F, 3600000.0F)
                    .sound(SoundType.STONE)
                    .noLootTable()));

    public static final RegistryObject<FacingPillarBlock> LOCKED_PILLAR_TOP = BLOCKS.register("locked_pillar_top",
            () -> new FacingPillarBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .instrument(NoteBlockInstrument.BASEDRUM)
                    .strength(-1.0F, 3600000.0F)
                    .sound(SoundType.STONE)
                    .noLootTable()));

    public static final RegistryObject<StairBlock> LOCKED_ANGELIC_STAIRS = BLOCKS.register("locked_angelic_stairs",
            () -> new StairBlock(() -> Blocks.BEDROCK.defaultBlockState(), BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .instrument(NoteBlockInstrument.BASEDRUM)
                    .strength(-1.0F, 3600000.0F)
                    .sound(SoundType.STONE)
                    .noLootTable()));

    public static final RegistryObject<SlabBlock> LOCKED_ANGELIC_SLAB = BLOCKS.register("locked_angelic_slab",
            () -> new SlabBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .instrument(NoteBlockInstrument.BASEDRUM)
                    .strength(-1.0F, 3600000.0F)
                    .sound(SoundType.STONE)
                    .noLootTable()));

    public static final RegistryObject<WallBlock> LOCKED_ANGELIC_WALL = BLOCKS.register("locked_angelic_wall",
            () -> new WallBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .instrument(NoteBlockInstrument.BASEDRUM)
                    .strength(-1.0F, 3600000.0F)
                    .sound(SoundType.STONE)
                    .forceSolidOn()
                    .noLootTable()));

    private static RegistryObject<BlockItem> blockItem(RegistryObject<? extends Block> block) {
        return ITEMS.register(block.getId().getPath(), () -> new BlockItem(block.get(), new Item.Properties()));
    }

    // --- Diamond Dungeon Blocks (Unlocked Decorative + Locked Unbreakable + Mechanics) ---
    public static final RegistryObject<Block> ASTRAL_DIAMOND_STONE = BLOCKS.register("astral_diamond_stone",
            () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DIAMOND).instrument(NoteBlockInstrument.BASEDRUM)
                    .requiresCorrectToolForDrops().strength(2.5F, 6.0F).sound(SoundType.STONE)));
    public static final RegistryObject<Block> LOCKED_ASTRAL_DIAMOND_STONE = BLOCKS.register("locked_astral_diamond_stone",
            () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DIAMOND).instrument(NoteBlockInstrument.BASEDRUM)
                    .strength(-1.0F, 3600000.0F).sound(SoundType.STONE).noLootTable()));

    public static final RegistryObject<Block> LIGHT_ASTRAL_DIAMOND_STONE = BLOCKS.register("light_astral_diamond_stone",
            () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DIAMOND).instrument(NoteBlockInstrument.BASEDRUM)
                    .requiresCorrectToolForDrops().strength(2.5F, 6.0F).lightLevel(s -> 12).sound(SoundType.STONE)));
    public static final RegistryObject<Block> LOCKED_LIGHT_ASTRAL_DIAMOND_STONE = BLOCKS.register("locked_light_astral_diamond_stone",
            () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DIAMOND).instrument(NoteBlockInstrument.BASEDRUM)
                    .strength(-1.0F, 3600000.0F).lightLevel(s -> 12).sound(SoundType.STONE).noLootTable()));

    // Like Aether dungeon traps, only the single-use facade is locked. Stepping exposes ordinary stone.
    public static final RegistryObject<TrappedAstralStoneBlock> TRAPPED_ASTRAL_DIAMOND_STONE =
            BLOCKS.register("trapped_astral_diamond_stone", () -> new TrappedAstralStoneBlock(
                    BlockBehaviour.Properties.copy(LOCKED_ASTRAL_DIAMOND_STONE.get()).noLootTable(), false));
    public static final RegistryObject<TrappedAstralStoneBlock> TRAPPED_LIGHT_ASTRAL_DIAMOND_STONE =
            BLOCKS.register("trapped_light_astral_diamond_stone", () -> new TrappedAstralStoneBlock(
                    BlockBehaviour.Properties.copy(LOCKED_LIGHT_ASTRAL_DIAMOND_STONE.get())
                            .lightLevel(s -> 10).noLootTable(), true));

    public static final RegistryObject<RotatedPillarBlock> DIAMOND_PILLAR = BLOCKS.register("diamond_pillar",
            () -> new RotatedPillarBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DIAMOND).instrument(NoteBlockInstrument.BASEDRUM)
                    .requiresCorrectToolForDrops().strength(2.5F, 6.0F).sound(SoundType.STONE)));
    public static final RegistryObject<RotatedPillarBlock> LOCKED_DIAMOND_PILLAR = BLOCKS.register("locked_diamond_pillar",
            () -> new RotatedPillarBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DIAMOND).instrument(NoteBlockInstrument.BASEDRUM)
                    .strength(-1.0F, 3600000.0F).sound(SoundType.STONE).noLootTable()));

    public static final RegistryObject<FacingPillarBlock> DIAMOND_PILLAR_TOP = BLOCKS.register("diamond_pillar_top",
            () -> new FacingPillarBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DIAMOND).instrument(NoteBlockInstrument.BASEDRUM)
                    .requiresCorrectToolForDrops().strength(2.5F, 6.0F).sound(SoundType.STONE)));
    public static final RegistryObject<FacingPillarBlock> LOCKED_DIAMOND_PILLAR_TOP = BLOCKS.register("locked_diamond_pillar_top",
            () -> new FacingPillarBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DIAMOND).instrument(NoteBlockInstrument.BASEDRUM)
                    .strength(-1.0F, 3600000.0F).sound(SoundType.STONE).noLootTable()));

    public static final RegistryObject<StairBlock> DIAMOND_STAIRS = BLOCKS.register("diamond_stairs",
            () -> new StairBlock(() -> ASTRAL_DIAMOND_STONE.get().defaultBlockState(), BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DIAMOND).instrument(NoteBlockInstrument.BASEDRUM)
                    .requiresCorrectToolForDrops().strength(2.5F, 6.0F).sound(SoundType.STONE)));
    public static final RegistryObject<StairBlock> LOCKED_DIAMOND_STAIRS = BLOCKS.register("locked_diamond_stairs",
            () -> new StairBlock(() -> Blocks.BEDROCK.defaultBlockState(), BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DIAMOND).instrument(NoteBlockInstrument.BASEDRUM)
                    .strength(-1.0F, 3600000.0F).sound(SoundType.STONE).noLootTable()));

    public static final RegistryObject<SlabBlock> DIAMOND_SLAB = BLOCKS.register("diamond_slab",
            () -> new SlabBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DIAMOND).instrument(NoteBlockInstrument.BASEDRUM)
                    .requiresCorrectToolForDrops().strength(2.5F, 6.0F).sound(SoundType.STONE)));
    public static final RegistryObject<SlabBlock> LOCKED_DIAMOND_SLAB = BLOCKS.register("locked_diamond_slab",
            () -> new SlabBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DIAMOND).instrument(NoteBlockInstrument.BASEDRUM)
                    .strength(-1.0F, 3600000.0F).sound(SoundType.STONE).noLootTable()));

    public static final RegistryObject<WallBlock> DIAMOND_WALL = BLOCKS.register("diamond_wall",
            () -> new WallBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DIAMOND).instrument(NoteBlockInstrument.BASEDRUM)
                    .requiresCorrectToolForDrops().strength(2.5F, 6.0F).sound(SoundType.STONE).forceSolidOn()));
    public static final RegistryObject<WallBlock> LOCKED_DIAMOND_WALL = BLOCKS.register("locked_diamond_wall",
            () -> new WallBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DIAMOND).instrument(NoteBlockInstrument.BASEDRUM)
                    .strength(-1.0F, 3600000.0F).sound(SoundType.STONE).forceSolidOn().noLootTable()));

    public static final RegistryObject<GlassBlock> CELESTIAL_CRYSTAL_GLASS = BLOCKS.register("celestial_crystal_glass",
            () -> new GlassBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DIAMOND).instrument(NoteBlockInstrument.HAT)
                    .strength(0.6F, 2.0F).sound(SoundType.GLASS).lightLevel(s -> 10).noOcclusion()
                    .isValidSpawn((s, g, p, e) -> false).isRedstoneConductor((s, g, p) -> false)
                    .isSuffocating((s, g, p) -> false).isViewBlocking((s, g, p) -> false)));
    public static final RegistryObject<GlassBlock> LOCKED_CELESTIAL_CRYSTAL_GLASS = BLOCKS.register("locked_celestial_crystal_glass",
            () -> new GlassBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DIAMOND).instrument(NoteBlockInstrument.HAT)
                    .strength(-1.0F, 3600000.0F).sound(SoundType.GLASS).lightLevel(s -> 10).noOcclusion()
                    .isValidSpawn((s, g, p, e) -> false).isRedstoneConductor((s, g, p) -> false)
                    .isSuffocating((s, g, p) -> false).isViewBlocking((s, g, p) -> false).noLootTable()));

    public static final RegistryObject<StarStationBlock> STAR_MIRROR = BLOCKS.register("star_mirror", StarStationBlock::new);
    public static final RegistryObject<StarStationBlock> POOL_ALTAR = BLOCKS.register("pool_altar", StarStationBlock::new);

    public static final RegistryObject<DaylightBarrierBlock> DAYLIGHT_BARRIER = BLOCKS.register("daylight_barrier",
            () -> new DaylightBarrierBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.GOLD).dynamicShape().strength(-1.0F, 3600000.0F).sound(SoundType.AMETHYST)
                    .lightLevel(s -> 11).noOcclusion().isValidSpawn((s, g, p, e) -> false)
                    .isRedstoneConductor((s, g, p) -> false).isSuffocating((s, g, p) -> false)
                    .isViewBlocking((s, g, p) -> false).noLootTable()));

    public static final RegistryObject<AstralRiftBlock> ASTRAL_RIFT = BLOCKS.register("astral_rift",
            () -> new AstralRiftBlock(false, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DIAMOND).noCollission().noOcclusion()
                    .strength(-1.0F, 3600000.0F).lightLevel(s -> 14).noLootTable()));

    public static final RegistryObject<AstralRiftBlock> LUNAR_RETURN_RIFT = BLOCKS.register("lunar_return_rift",
            () -> new AstralRiftBlock(true, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DIAMOND).noCollission().noOcclusion()
                    .strength(-1.0F, 3600000.0F).lightLevel(s -> 5).noLootTable()));

    public static final RegistryObject<LunarMirrorSurfaceBlock> LUNAR_MIRROR_SURFACE = BLOCKS.register("lunar_mirror_surface",
            () -> new LunarMirrorSurfaceBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLUE).strength(-1.0F, 3600000.0F)
                    .sound(new SoundType(0.28F, 1.50F,
                            net.minecraft.sounds.SoundEvents.PLAYER_SPLASH,
                            net.minecraft.sounds.SoundEvents.GENERIC_SWIM,
                            net.minecraft.sounds.SoundEvents.PLAYER_SPLASH,
                            net.minecraft.sounds.SoundEvents.GENERIC_SWIM,
                            net.minecraft.sounds.SoundEvents.PLAYER_SPLASH))
                    .lightLevel(s -> 6)
                    .noOcclusion().isViewBlocking((s, g, p) -> false).noLootTable()));

    public static final RegistryObject<BlockItem> ASTRAL_DIAMOND_STONE_ITEM =
            blockItem(ASTRAL_DIAMOND_STONE);
    public static final RegistryObject<BlockItem> LIGHT_ASTRAL_DIAMOND_STONE_ITEM =
            blockItem(LIGHT_ASTRAL_DIAMOND_STONE);
    public static final RegistryObject<BlockItem> TRAPPED_ASTRAL_DIAMOND_STONE_ITEM =
            blockItem(TRAPPED_ASTRAL_DIAMOND_STONE);
    public static final RegistryObject<BlockItem> TRAPPED_LIGHT_ASTRAL_DIAMOND_STONE_ITEM =
            blockItem(TRAPPED_LIGHT_ASTRAL_DIAMOND_STONE);
    public static final RegistryObject<BlockItem> DIAMOND_PILLAR_ITEM =
            blockItem(DIAMOND_PILLAR);
    public static final RegistryObject<BlockItem> DIAMOND_PILLAR_TOP_ITEM =
            blockItem(DIAMOND_PILLAR_TOP);
    public static final RegistryObject<BlockItem> DIAMOND_STAIRS_ITEM =
            blockItem(DIAMOND_STAIRS);
    public static final RegistryObject<BlockItem> DIAMOND_SLAB_ITEM =
            blockItem(DIAMOND_SLAB);
    public static final RegistryObject<BlockItem> DIAMOND_WALL_ITEM =
            blockItem(DIAMOND_WALL);
    public static final RegistryObject<BlockItem> CELESTIAL_CRYSTAL_GLASS_ITEM =
            blockItem(CELESTIAL_CRYSTAL_GLASS);

    public static final RegistryObject<Item> REMATCH_TOKEN = ITEMS.register("rematch_token",
            () -> new RematchTokenItem(new Item.Properties().rarity(Rarity.RARE)));
    public static final RegistryObject<Item> DAWNWING_CHARM = ITEMS.register("dawnwing_charm",
            () -> new com.aetherteam.aether.item.accessories.AccessoryItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));
    public static final RegistryObject<Item> SERAPH_WHISTLE = ITEMS.register("seraph_whistle",
            () -> new SeraphWhistleItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));

    public static final RegistryObject<BlockEntityType<SolarSanctumPortalBlockEntity>> SOLAR_SANCTUM_PORTAL_BE =
            BLOCK_ENTITIES.register("solar_sanctum_portal", () ->
                    BlockEntityType.Builder.of(SolarSanctumPortalBlockEntity::new, SOLAR_SANCTUM_PORTAL.get()).build(null));
    public static final RegistryObject<BlockEntityType<DaylightBarrierBlockEntity>> DAYLIGHT_BARRIER_BE =
            BLOCK_ENTITIES.register("daylight_barrier", () ->
                    BlockEntityType.Builder.of(DaylightBarrierBlockEntity::new, DAYLIGHT_BARRIER.get()).build(null));
    public static final RegistryObject<BlockEntityType<AstralRiftBlockEntity>> ASTRAL_RIFT_BE =
            BLOCK_ENTITIES.register("astral_rift", () ->
                    BlockEntityType.Builder.of(AstralRiftBlockEntity::new, ASTRAL_RIFT.get(), LUNAR_RETURN_RIFT.get()).build(null));

    // --- Remastered Boss Core Drop Items ---
    public static final RegistryObject<Item> BRONZE_CORE_SHARD = ITEMS.register("bronze_core_shard",
            () -> new Item(new Item.Properties().rarity(Rarity.RARE)));
    public static final RegistryObject<Item> VALKYRIE_PLUME = ITEMS.register("valkyrie_plume",
            () -> new Item(new Item.Properties().rarity(Rarity.RARE)));
    public static final RegistryObject<Item> SOLAR_EMBER = ITEMS.register("solar_ember",
            () -> new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant()));
    public static final ResourceLocation DIAMOND_DUNGEON_KIND =
            ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "diamond");
    public static final RegistryObject<Item> DIAMOND_DUNGEON_KEY = ITEMS.register("diamond_dungeon_key",
            () -> new DungeonKeyItem(DIAMOND_DUNGEON_KIND, new Item.Properties().stacksTo(16).rarity(Rarity.EPIC)));
    public static final RegistryObject<Item> ASTRAL_DIAMOND_SHARD = ITEMS.register("astral_diamond_shard",
            () -> new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant()));

    // --- Remastered Boss Entities ---
    public static final RegistryObject<EntityType<RemasteredSliderEntity>> REMASTERED_SLIDER =
            ENTITIES.register("remastered_slider", () -> EntityType.Builder.of(RemasteredSliderEntity::new, MobCategory.MONSTER)
                    .sized(2.05F, 2.05F).fireImmune().clientTrackingRange(12).updateInterval(2).build("remastered_slider"));

    public static final RegistryObject<EntityType<LittleSliderEntity>> LITTLE_SLIDER =
            ENTITIES.register("little_slider", () -> EntityType.Builder.of(LittleSliderEntity::new, MobCategory.MONSTER)
                    .sized(0.95F, 0.95F).fireImmune().clientTrackingRange(10).updateInterval(3).build("little_slider"));

    public static final RegistryObject<EntityType<SliderConstructEntity>> SLIDER_CONSTRUCT =
            ENTITIES.register("slider_construct", () -> EntityType.Builder.<SliderConstructEntity>of(SliderConstructEntity::new, MobCategory.MISC)
                    .sized(0.8F, 0.8F).fireImmune().clientTrackingRange(14).updateInterval(2).build("slider_construct"));

    public static final RegistryObject<EntityType<SliderWallMuralEntity>> SLIDER_WALL_MURAL =
            ENTITIES.register("slider_wall_mural", () -> EntityType.Builder.<SliderWallMuralEntity>of(SliderWallMuralEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F).fireImmune().clientTrackingRange(12).updateInterval(20).build("slider_wall_mural"));

    public static final RegistryObject<EntityType<RemasteredValkyrieQueenEntity>> REMASTERED_VALKYRIE_QUEEN =
            ENTITIES.register("remastered_valkyrie_queen", () -> EntityType.Builder.of(RemasteredValkyrieQueenEntity::new, MobCategory.MONSTER)
                    .sized(1.05F, 3.45F).clientTrackingRange(12).build("remastered_valkyrie_queen"));

    public static final RegistryObject<EntityType<ValkyrieGuardEntity>> VALKYRIE_GUARD =
            ENTITIES.register("valkyrie_guard", () -> EntityType.Builder.of(ValkyrieGuardEntity::new, MobCategory.MONSTER)
                    .sized(0.72F, 2.05F).clientTrackingRange(12).build("valkyrie_guard"));

    public static final RegistryObject<EntityType<RemasteredSunSpiritEntity>> REMASTERED_SUN_SPIRIT =
            ENTITIES.register("remastered_sun_spirit", () -> EntityType.Builder.of(RemasteredSunSpiritEntity::new, MobCategory.MONSTER)
                    .sized(2.1F, 3.1F).fireImmune().clientTrackingRange(14).build("remastered_sun_spirit"));

    public static final RegistryObject<EntityType<LegendarySunSpiritEntity>> LEGENDARY_SUN_SPIRIT =
            ENTITIES.register("legendary_sun_spirit", () -> EntityType.Builder.of(LegendarySunSpiritEntity::new, MobCategory.MONSTER)
                    .sized(3.2F, 3.6F).fireImmune().clientTrackingRange(20).updateInterval(2).build("legendary_sun_spirit"));

    public static final RegistryObject<EntityType<SunConstructEntity>> SUN_CONSTRUCT =
            ENTITIES.register("sun_construct", () -> EntityType.Builder.<SunConstructEntity>of(SunConstructEntity::new, MobCategory.MISC)
                    .sized(1.4F, 1.4F).fireImmune().clientTrackingRange(20).updateInterval(2).build("sun_construct"));

    // --- Boss Projectiles & Interactive Arena Entities ---
    public static final RegistryObject<EntityType<SliderStonePlateEntity>> SLIDER_STONE_PLATE =
            ENTITIES.register("slider_stone_plate", () -> EntityType.Builder.<SliderStonePlateEntity>of(SliderStonePlateEntity::new, MobCategory.MISC)
                    .sized(0.8F, 0.5F).clientTrackingRange(8).updateInterval(3).build("slider_stone_plate"));

    public static final RegistryObject<EntityType<ValkyrieThunderOrbEntity>> VALKYRIE_THUNDER_ORB =
            ENTITIES.register("valkyrie_thunder_orb", () -> EntityType.Builder.<ValkyrieThunderOrbEntity>of(ValkyrieThunderOrbEntity::new, MobCategory.MISC)
                    .sized(0.42F, 0.42F).clientTrackingRange(10).updateInterval(2).build("valkyrie_thunder_orb"));

    public static final RegistryObject<EntityType<ValkyrieHeavenSpearEntity>> VALKYRIE_HEAVEN_SPEAR =
            ENTITIES.register("valkyrie_heaven_spear", () -> EntityType.Builder.<ValkyrieHeavenSpearEntity>of(ValkyrieHeavenSpearEntity::new, MobCategory.MISC)
                    .sized(1.0F, 3.0F).clientTrackingRange(10).updateInterval(3).build("valkyrie_heaven_spear"));

    public static final RegistryObject<EntityType<ValkyrieFeatherBladeEntity>> VALKYRIE_FEATHER_BLADE =
            ENTITIES.register("valkyrie_feather_blade", () -> EntityType.Builder.<ValkyrieFeatherBladeEntity>of(ValkyrieFeatherBladeEntity::new, MobCategory.MISC)
                    .sized(0.55F, 0.55F).clientTrackingRange(12).updateInterval(4).build("valkyrie_feather_blade"));

    public static final RegistryObject<EntityType<ValkyrieBoomerangLanceEntity>> VALKYRIE_BOOMERANG_LANCE =
            ENTITIES.register("valkyrie_boomerang_lance", () -> EntityType.Builder.<ValkyrieBoomerangLanceEntity>of(ValkyrieBoomerangLanceEntity::new, MobCategory.MISC)
                    .sized(0.75F, 0.75F).fireImmune().clientTrackingRange(14).updateInterval(2).build("valkyrie_boomerang_lance"));

    public static final RegistryObject<EntityType<ValkyrieSeraphCloneEntity>> VALKYRIE_SERAPH_CLONE =
            ENTITIES.register("valkyrie_seraph_clone", () -> EntityType.Builder.<ValkyrieSeraphCloneEntity>of(ValkyrieSeraphCloneEntity::new, MobCategory.MISC)
                    .sized(1.05F, 3.45F).fireImmune().clientTrackingRange(14).updateInterval(2).build("valkyrie_seraph_clone"));

    public static final RegistryObject<EntityType<SunFrostOrbEntity>> SUN_FROST_ORB =
            ENTITIES.register("sun_frost_orb", () -> EntityType.Builder.<SunFrostOrbEntity>of(SunFrostOrbEntity::new, MobCategory.MISC)
                    .sized(1.1F, 1.1F).clientTrackingRange(10).updateInterval(4).build("sun_frost_orb"));

    public static final RegistryObject<EntityType<SunSolarFireballEntity>> SUN_SOLAR_FIREBALL =
            ENTITIES.register("sun_solar_fireball", () -> EntityType.Builder.<SunSolarFireballEntity>of(SunSolarFireballEntity::new, MobCategory.MISC)
                    .sized(0.85F, 0.85F).clientTrackingRange(10).updateInterval(4).build("sun_solar_fireball"));

    public static final RegistryObject<EntityType<SunMeteorEntity>> SUN_METEOR =
            ENTITIES.register("sun_meteor", () -> EntityType.Builder.<SunMeteorEntity>of(SunMeteorEntity::new, MobCategory.MISC)
                    .sized(2.2F, 2.2F).clientTrackingRange(12).updateInterval(10).build("sun_meteor"));

    public static final RegistryObject<EntityType<FrostSundialCrystalEntity>> FROST_SUNDIAL_CRYSTAL =
            ENTITIES.register("frost_sundial_crystal", () -> EntityType.Builder.<FrostSundialCrystalEntity>of(FrostSundialCrystalEntity::new, MobCategory.MISC)
                    .sized(1.1F, 1.6F).clientTrackingRange(12).updateInterval(4).build("frost_sundial_crystal"));

    // --- Diamond Dungeon Boss & Lunar Arena Entities ---
    public static final RegistryObject<EntityType<StarGuardian>> STAR_GUARDIAN =
            ENTITIES.register("star_guardian", () -> EntityType.Builder.<StarGuardian>of(StarGuardian::new, MobCategory.MONSTER)
                    .sized(0.67F, 2.05F).fireImmune().clientTrackingRange(8).updateInterval(2).build("star_guardian"));
    // Keep the shared trial ID readable in old saves. Eggs, dispensers and /summon use distinct types.
    public static final RegistryObject<EntityType<StarGuardian>> STAR_SENTINEL = guardian("star_sentinel", 2);
    public static final RegistryObject<EntityType<StarGuardian>> MIRROR_MAGE = guardian("mirror_mage", 1);
    public static final RegistryObject<EntityType<StarGuardian>> STAR_BLADE = guardian("star_blade", 0);
    public static final RegistryObject<EntityType<AstralLunarisEntity>> ASTRAL_LUNARIS =
            ENTITIES.register("astral_lunaris", () -> EntityType.Builder.of(AstralLunarisEntity::new, MobCategory.MONSTER)
                    .sized(1.45F, 3.85F).fireImmune().clientTrackingRange(20).updateInterval(2).build("astral_lunaris"));
    public static final RegistryObject<EntityType<AstralPrismEntity>> ASTRAL_PRISM =
            ENTITIES.register("astral_prism", () -> EntityType.Builder.<AstralPrismEntity>of(AstralPrismEntity::new, MobCategory.MISC)
                    .sized(2.6F, 3.6F).fireImmune().clientTrackingRange(20).updateInterval(2).build("astral_prism"));
    public static final RegistryObject<EntityType<LunarOrbEntity>> LUNAR_ORB =
            ENTITIES.register("lunar_orb", () -> EntityType.Builder.<LunarOrbEntity>of(LunarOrbEntity::new, MobCategory.MISC)
                    .sized(1.05F, 1.05F).fireImmune().clientTrackingRange(16).updateInterval(1).build("lunar_orb"));
    public static final RegistryObject<EntityType<LunarMirageEntity>> LUNAR_MIRAGE =
            ENTITIES.register("lunar_mirage", () -> EntityType.Builder.<LunarMirageEntity>of(LunarMirageEntity::new, MobCategory.MISC)
                    .sized(1.15F, 3.2F).fireImmune().clientTrackingRange(16).updateInterval(3).build("lunar_mirage"));
    public static final RegistryObject<EntityType<AstralMeteorEntity>> ASTRAL_METEOR =
            ENTITIES.register("astral_meteor", () -> EntityType.Builder.<AstralMeteorEntity>of(AstralMeteorEntity::new, MobCategory.MISC)
                    .sized(1.4F, 1.4F).fireImmune().clientTrackingRange(16).updateInterval(1).build("astral_meteor"));
    public static final RegistryObject<EntityType<LunarCrescentWaveEntity>> LUNAR_CRESCENT_WAVE =
            ENTITIES.register("lunar_crescent_wave", () -> EntityType.Builder.<LunarCrescentWaveEntity>of(LunarCrescentWaveEntity::new, MobCategory.MISC)
                    .sized(3.2F, 2.2F).fireImmune().clientTrackingRange(20).updateInterval(1).build("lunar_crescent_wave"));

    // --- Spawn Eggs ---
    public static final RegistryObject<Item> SLIDER_SPAWN_EGG = ITEMS.register("remastered_slider_spawn_egg",
            () -> new ForgeSpawnEggItem(REMASTERED_SLIDER, 0x7A7A7A, 0x4FA3FF, new Item.Properties()));
    public static final RegistryObject<Item> VALKYRIE_QUEEN_SPAWN_EGG = ITEMS.register("remastered_valkyrie_queen_spawn_egg",
            () -> new ForgeSpawnEggItem(REMASTERED_VALKYRIE_QUEEN, 0xE7EDFD, 0xE8B627, new Item.Properties()));
    public static final RegistryObject<Item> VALKYRIE_GUARD_SPAWN_EGG = ITEMS.register("valkyrie_guard_spawn_egg",
            () -> new ForgeSpawnEggItem(VALKYRIE_GUARD, 0xD5E4EE, 0xB99448, new Item.Properties()));
    public static final RegistryObject<Item> SUN_SPIRIT_SPAWN_EGG = ITEMS.register("remastered_sun_spirit_spawn_egg",
            () -> new ForgeSpawnEggItem(REMASTERED_SUN_SPIRIT, 0xF58B00, 0x3F3F42, new Item.Properties()));
    public static final RegistryObject<Item> LEGENDARY_SUN_SPIRIT_SPAWN_EGG = ITEMS.register("legendary_sun_spirit_spawn_egg",
            () -> new ForgeSpawnEggItem(LEGENDARY_SUN_SPIRIT, 0xFF6A00, 0xFFD93B, new Item.Properties()));
    public static final RegistryObject<Item> ASTRAL_LUNARIS_SPAWN_EGG = ITEMS.register("astral_lunaris_spawn_egg",
            () -> new ForgeSpawnEggItem(ASTRAL_LUNARIS, 0x1A2548, 0x6EE6FF, new Item.Properties()));
    public static final RegistryObject<Item> STAR_SENTINEL_SPAWN_EGG = ITEMS.register("star_sentinel_spawn_egg",
            () -> new ForgeSpawnEggItem(STAR_SENTINEL, 0x293E60, 0xF7D092, new Item.Properties()));
    public static final RegistryObject<Item> MIRROR_MAGE_SPAWN_EGG = ITEMS.register("mirror_mage_spawn_egg",
            () -> new ForgeSpawnEggItem(MIRROR_MAGE, 0x45316C, 0xD8C2FF, new Item.Properties()));
    public static final RegistryObject<Item> STAR_BLADE_SPAWN_EGG = ITEMS.register("star_blade_spawn_egg",
            () -> new ForgeSpawnEggItem(STAR_BLADE, 0x395B82, 0x63E4E4, new Item.Properties()));

    // --- Remastered Structures & Pieces ---
    public static final RegistryObject<StructureType<BronzeSanctumStructure>> BRONZE_SANCTUM_STRUCTURE =
            STRUCTURE_TYPES.register("bronze_sanctum", () -> () -> BronzeSanctumStructure.CODEC);
    public static final RegistryObject<StructureType<SilverAcropolisStructure>> SILVER_ACROPOLIS_STRUCTURE =
            STRUCTURE_TYPES.register("silver_acropolis", () -> () -> SilverAcropolisStructure.CODEC);
    public static final RegistryObject<StructureType<SolarCitadelStructure>> SOLAR_CITADEL_STRUCTURE =
            STRUCTURE_TYPES.register("solar_citadel", () -> () -> SolarCitadelStructure.CODEC);
    public static final RegistryObject<StructureType<DiamondAcropolisStructure>> DIAMOND_DUNGEON_STRUCTURE =
            STRUCTURE_TYPES.register("diamond_dungeon", () -> () -> DiamondAcropolisStructure.CODEC);

    public static final RegistryObject<StructurePieceType> BRONZE_SANCTUM_PIECE =
            STRUCTURE_PIECES.register("bronze_sanctum_piece", () -> BronzeSanctumStructure.Piece::new);
    public static final RegistryObject<StructurePieceType> BRONZE_STAIRWELL_PIECE =
            STRUCTURE_PIECES.register("bronze_stairwell_piece", () -> BronzeSanctumStructure.StairwellPiece::new);
    public static final RegistryObject<StructurePieceType> BRONZE_TERRAIN_SHELL_PIECE =
            STRUCTURE_PIECES.register("bronze_terrain_shell_piece", () -> BronzeSanctumStructure.TerrainShellPiece::new);
    public static final RegistryObject<StructurePieceType> BRONZE_GUARDIANS_PIECE =
            STRUCTURE_PIECES.register("bronze_guardians_piece", () -> BronzeSanctumStructure.GuardiansPiece::new);
    public static final RegistryObject<StructurePieceType> SILVER_ACROPOLIS_PIECE =
            STRUCTURE_PIECES.register("silver_acropolis_piece", () -> SilverAcropolisStructure.Piece::new);
    public static final RegistryObject<StructurePieceType> SILVER_THRONE_ROOM_PIECE =
            STRUCTURE_PIECES.register("silver_throne_room", () -> SilverThroneRoomPiece::new);
    public static final RegistryObject<StructurePieceType> SILVER_GRAND_THRONE_HALL_PIECE =
            STRUCTURE_PIECES.register("silver_grand_throne_hall", () -> SilverGrandThroneHallPiece::new);
    public static final RegistryObject<StructurePieceType> SILVER_ACROPOLIS_FACADE_PIECE =
            STRUCTURE_PIECES.register("silver_acropolis_facade", () -> SilverAcropolisFacadePiece::new);
    public static final RegistryObject<StructurePieceType> SOLAR_CITADEL_PIECE =
            STRUCTURE_PIECES.register("solar_citadel_piece", () -> SolarCitadelStructure.Piece::new);
    public static final RegistryObject<StructurePieceType> DIAMOND_DUNGEON_PIECE =
            STRUCTURE_PIECES.register("diamond_dungeon_piece", () -> DiamondAcropolisStructure.Piece::new);

    // --- Creative Tab ---
    public static final RegistryObject<CreativeModeTab> MAIN_TAB = CREATIVE_TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.aether_reforged.main"))
                    .icon(() -> new ItemStack(SOLAR_EMBER.get()))
                    .displayItems((params, output) -> {
                        output.accept(REMATCH_TOKEN.get());
                        output.accept(SERAPH_WHISTLE.get());
                        output.accept(DAWNWING_CHARM.get());
                        output.accept(BRONZE_CORE_SHARD.get());
                        output.accept(VALKYRIE_PLUME.get());
                        output.accept(SOLAR_EMBER.get());
                        output.accept(DIAMOND_DUNGEON_KEY.get());
                        output.accept(ASTRAL_DIAMOND_SHARD.get());
                        output.accept(ASTRAL_DIAMOND_STONE_ITEM.get());
                        output.accept(LIGHT_ASTRAL_DIAMOND_STONE_ITEM.get());
                        output.accept(TRAPPED_ASTRAL_DIAMOND_STONE_ITEM.get());
                        output.accept(TRAPPED_LIGHT_ASTRAL_DIAMOND_STONE_ITEM.get());
                        output.accept(DIAMOND_PILLAR_ITEM.get());
                        output.accept(DIAMOND_PILLAR_TOP_ITEM.get());
                        output.accept(DIAMOND_STAIRS_ITEM.get());
                        output.accept(DIAMOND_SLAB_ITEM.get());
                        output.accept(DIAMOND_WALL_ITEM.get());
                        output.accept(CELESTIAL_CRYSTAL_GLASS_ITEM.get());
                        output.accept(SLIDER_SPAWN_EGG.get());
                        output.accept(VALKYRIE_QUEEN_SPAWN_EGG.get());
                        output.accept(VALKYRIE_GUARD_SPAWN_EGG.get());
                        output.accept(SUN_SPIRIT_SPAWN_EGG.get());
                        output.accept(LEGENDARY_SUN_SPIRIT_SPAWN_EGG.get());
                        output.accept(ASTRAL_LUNARIS_SPAWN_EGG.get());
                        output.accept(STAR_SENTINEL_SPAWN_EGG.get());
                        output.accept(MIRROR_MAGE_SPAWN_EGG.get());
                        output.accept(STAR_BLADE_SPAWN_EGG.get());
                    })
                    .build());

    private ModRegistries() {}

    private static RegistryObject<EntityType<StarGuardian>> guardian(String id, int slot) {
        return ENTITIES.register(id, () -> {
            var builder = EntityType.Builder.<StarGuardian>of(
                    (type, level) -> new StarGuardian(type, level, slot), MobCategory.MONSTER);
            if (slot == 2) {
                var heavy = StarGuardian.HEAVY;
                builder.sized(heavy.width, heavy.height);
            } else {
                builder.sized(0.67F, 2.05F);
            }
            return builder.fireImmune().clientTrackingRange(8).updateInterval(2).build(id);
        });
    }

    public static void registerAll(IEventBus modBus) {
        EFFECTS.register(modBus);
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        ENTITIES.register(modBus);
        STRUCTURE_TYPES.register(modBus);
        STRUCTURE_PIECES.register(modBus);
        CREATIVE_TABS.register(modBus);
        SOUND_EVENTS.register(modBus);
    }

    public static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(REMASTERED_SLIDER.get(), RemasteredSliderEntity.createAttributes().build());
        event.put(LITTLE_SLIDER.get(), LittleSliderEntity.createAttributes().build());
        event.put(REMASTERED_VALKYRIE_QUEEN.get(), RemasteredValkyrieQueenEntity.createAttributes().build());
        event.put(VALKYRIE_GUARD.get(), ValkyrieGuardEntity.createAttributes().build());
        event.put(REMASTERED_SUN_SPIRIT.get(), RemasteredSunSpiritEntity.createAttributes().build());
        event.put(LEGENDARY_SUN_SPIRIT.get(), LegendarySunSpiritEntity.createAttributes().build());
        event.put(STAR_GUARDIAN.get(), StarGuardian.createAttributes().build());
        event.put(STAR_SENTINEL.get(), StarGuardian.createAttributes().build());
        event.put(MIRROR_MAGE.get(), StarGuardian.createAttributes().build());
        event.put(STAR_BLADE.get(), StarGuardian.createAttributes().build());
        event.put(ASTRAL_LUNARIS.get(), AstralLunarisEntity.createAttributes().build());
    }
}
