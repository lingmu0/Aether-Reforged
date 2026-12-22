package net.xuwu.aetherreforged.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.client.hud.ReforgedBossHud;
import net.xuwu.aetherreforged.client.vfx.AstralRiftTransition;
import net.xuwu.aetherreforged.client.vfx.LunarFinale;
import net.xuwu.aetherreforged.client.vfx.SolarPortalClientHooks;
import net.xuwu.aetherreforged.client.vfx.TelegraphRenderer;

import java.util.UUID;

public final class ModNetworking {
    private ModNetworking() {}

    public enum BossTheme {
        BRONZE(0),
        SILVER(1),
        GOLD(2),
        SOLAR_SERVANT(3),
        DIAMOND(4);

        private final int id;

        BossTheme(int id) {
            this.id = id;
        }

        public int id() {
            return id;
        }

        public static BossTheme byId(int id) {
            return switch (id) {
                case 1 -> SILVER;
                case 2 -> GOLD;
                case 3 -> SOLAR_SERVANT;
                case 4 -> DIAMOND;
                default -> BRONZE;
            };
        }
    }

    public enum TelegraphKind {
        CIRCLE(0),
        CHARGE_LANE(1),
        SHOCKWAVE_RING(2),
        CROSS_SIGIL(3),
        LASER_BEAM(4),
        CAMERA_SHAKE(5),
        BLOCK_SHOCKWAVE(6),
        EXCALIBUR_SLASH(7),
        CROSS_SANCTUM_GRID(8),
        VALKYRIE_SLASH_ARC(9),
        SOLAR_MARK(10), SOLAR_WAVE(11), SOLAR_RAY(12), SOLAR_BITS(13),
        LUNAR_MARK(14), LUNAR_WAVE(15), LUNAR_RAY(16), LUNAR_BITS(17),
        LUNAR_RIFT_GATE(18), LUNAR_FRACTURE_SLASH(19), LUNAR_COMET_BEAM(20),
        LUNAR_ERUPTION_PILLAR(21), LUNAR_SPIRIT_AVATAR(22), LUNAR_AFTERIMAGE(23),
        LUNAR_FROST_SPIRE(24), LUNAR_STAR_LIGHTNING(25), LUNAR_TWIN_IMPACT(26),
        LUNAR_ROTATING_CAGE(27), LUNAR_CHECKER_GRID(28),
        GUARD_SHARDS(29), GUARD_WAVE(30);

        private final int id;

        TelegraphKind(int id) {
            this.id = id;
        }

        public int id() {
            return id;
        }

        public static TelegraphKind byId(int id) {
            for (TelegraphKind k : values()) {
                if (k.id == id) {
                    return k;
                }
            }
            return CIRCLE;
        }
    }

    /**
     * Syncs active remastered boss HUD state (theme, health, secondary poise/shield bar, phase, stagger) to tracking players.
     */
    public record BossHudSyncPayload(
            String bossUuid,
            boolean active,
            int themeId,
            String bossName,
            float healthRatio,
            float secondaryRatio,
            String secondaryLabelKey,
            int phase,
            boolean staggered
    ) implements CustomPacketPayload {
        public static final Type<BossHudSyncPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "boss_hud_sync"));

        public static final StreamCodec<ByteBuf, BossHudSyncPayload> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public BossHudSyncPayload decode(ByteBuf buf) {
                String uuid = ByteBufCodecs.STRING_UTF8.decode(buf);
                boolean active = ByteBufCodecs.BOOL.decode(buf);
                int themeId = ByteBufCodecs.VAR_INT.decode(buf);
                String name = ByteBufCodecs.STRING_UTF8.decode(buf);
                float hp = ByteBufCodecs.FLOAT.decode(buf);
                float sec = ByteBufCodecs.FLOAT.decode(buf);
                String secKey = ByteBufCodecs.STRING_UTF8.decode(buf);
                int phase = ByteBufCodecs.VAR_INT.decode(buf);
                boolean staggered = ByteBufCodecs.BOOL.decode(buf);
                return new BossHudSyncPayload(uuid, active, themeId, name, hp, sec, secKey, phase, staggered);
            }

            @Override
            public void encode(ByteBuf buf, BossHudSyncPayload p) {
                ByteBufCodecs.STRING_UTF8.encode(buf, p.bossUuid);
                ByteBufCodecs.BOOL.encode(buf, p.active);
                ByteBufCodecs.VAR_INT.encode(buf, p.themeId);
                ByteBufCodecs.STRING_UTF8.encode(buf, p.bossName);
                ByteBufCodecs.FLOAT.encode(buf, p.healthRatio);
                ByteBufCodecs.FLOAT.encode(buf, p.secondaryRatio);
                ByteBufCodecs.STRING_UTF8.encode(buf, p.secondaryLabelKey);
                ByteBufCodecs.VAR_INT.encode(buf, p.phase);
                ByteBufCodecs.BOOL.encode(buf, p.staggered);
            }
        };

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Broadcasts visual ground telegraphs, shockwaves, sweeping beams, or camera shakes to nearby players.
     */
    public record ArenaTelegraphPayload(
            int kindId,
            double x,
            double y,
            double z,
            double endX,
            double endY,
            double endZ,
            float radius,
            int durationTicks,
            int argbColor
    ) implements CustomPacketPayload {
        public static final Type<ArenaTelegraphPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "arena_telegraph"));

        public static final StreamCodec<ByteBuf, ArenaTelegraphPayload> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public ArenaTelegraphPayload decode(ByteBuf buf) {
                int kindId = ByteBufCodecs.VAR_INT.decode(buf);
                double x = ByteBufCodecs.DOUBLE.decode(buf);
                double y = ByteBufCodecs.DOUBLE.decode(buf);
                double z = ByteBufCodecs.DOUBLE.decode(buf);
                double ex = ByteBufCodecs.DOUBLE.decode(buf);
                double ey = ByteBufCodecs.DOUBLE.decode(buf);
                double ez = ByteBufCodecs.DOUBLE.decode(buf);
                float radius = ByteBufCodecs.FLOAT.decode(buf);
                int duration = ByteBufCodecs.VAR_INT.decode(buf);
                int color = ByteBufCodecs.INT.decode(buf);
                return new ArenaTelegraphPayload(kindId, x, y, z, ex, ey, ez, radius, duration, color);
            }

            @Override
            public void encode(ByteBuf buf, ArenaTelegraphPayload p) {
                ByteBufCodecs.VAR_INT.encode(buf, p.kindId);
                ByteBufCodecs.DOUBLE.encode(buf, p.x);
                ByteBufCodecs.DOUBLE.encode(buf, p.y);
                ByteBufCodecs.DOUBLE.encode(buf, p.z);
                ByteBufCodecs.DOUBLE.encode(buf, p.endX);
                ByteBufCodecs.DOUBLE.encode(buf, p.endY);
                ByteBufCodecs.DOUBLE.encode(buf, p.endZ);
                ByteBufCodecs.FLOAT.encode(buf, p.radius);
                ByteBufCodecs.VAR_INT.encode(buf, p.durationTicks);
                ByteBufCodecs.INT.encode(buf, p.argbColor);
            }
        };

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Notifies the client immediately prior to a seamless Solar Sanctum pit dimension transfer
     * so it can suppress loading screens, preserve exact falling velocity, and render the instant VBO handoff.
     */
    public record SeamlessTransferPayload(
            int slotOriginX,
            int slotOriginZ,
            double velX,
            double velY,
            double velZ,
            float yaw,
            float pitch
    ) implements CustomPacketPayload {
        public static final Type<SeamlessTransferPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "seamless_transfer"));

        public static final StreamCodec<ByteBuf, SeamlessTransferPayload> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public SeamlessTransferPayload decode(ByteBuf buf) {
                return new SeamlessTransferPayload(
                        ByteBufCodecs.VAR_INT.decode(buf),
                        ByteBufCodecs.VAR_INT.decode(buf),
                        ByteBufCodecs.DOUBLE.decode(buf),
                        ByteBufCodecs.DOUBLE.decode(buf),
                        ByteBufCodecs.DOUBLE.decode(buf),
                        ByteBufCodecs.FLOAT.decode(buf),
                        ByteBufCodecs.FLOAT.decode(buf)
                );
            }

            @Override
            public void encode(ByteBuf buf, SeamlessTransferPayload p) {
                ByteBufCodecs.VAR_INT.encode(buf, p.slotOriginX);
                ByteBufCodecs.VAR_INT.encode(buf, p.slotOriginZ);
                ByteBufCodecs.DOUBLE.encode(buf, p.velX);
                ByteBufCodecs.DOUBLE.encode(buf, p.velY);
                ByteBufCodecs.DOUBLE.encode(buf, p.velZ);
                ByteBufCodecs.FLOAT.encode(buf, p.yaw);
                ByteBufCodecs.FLOAT.encode(buf, p.pitch);
            }
        };

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Triggers the seamless 3D-to-fullscreen Astral Rift Expansion transition on the client
     * directly from the clicked entrance/return portal's exact world position.
     */
    public record AstralRiftTransitionPayload(
            boolean toLunar,
            int riftX,
            int riftY,
            int riftZ,
            int openTicks
    ) implements CustomPacketPayload {
        public static final Type<AstralRiftTransitionPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "astral_rift_transition"));

        public static final StreamCodec<ByteBuf, AstralRiftTransitionPayload> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public AstralRiftTransitionPayload decode(ByteBuf buf) {
                return new AstralRiftTransitionPayload(
                        ByteBufCodecs.BOOL.decode(buf),
                        ByteBufCodecs.VAR_INT.decode(buf),
                        ByteBufCodecs.VAR_INT.decode(buf),
                        ByteBufCodecs.VAR_INT.decode(buf),
                        ByteBufCodecs.VAR_INT.decode(buf)
                );
            }

            @Override
            public void encode(ByteBuf buf, AstralRiftTransitionPayload p) {
                ByteBufCodecs.BOOL.encode(buf, p.toLunar);
                ByteBufCodecs.VAR_INT.encode(buf, p.riftX);
                ByteBufCodecs.VAR_INT.encode(buf, p.riftY);
                ByteBufCodecs.VAR_INT.encode(buf, p.riftZ);
                ByteBufCodecs.VAR_INT.encode(buf, p.openTicks);
            }
        };

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Sends an additive velocity impulse directly to a client player (e.g., gravitational pull from Lunar skills)
     * so player movement stays responsive and jumping/sprinting are never wiped by server motion snapshots.
     */
    public record PlayerImpulsePayload(
            double dx,
            double dy,
            double dz
    ) implements CustomPacketPayload {
        public static final Type<PlayerImpulsePayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "player_impulse"));

        public static final StreamCodec<ByteBuf, PlayerImpulsePayload> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public PlayerImpulsePayload decode(ByteBuf buf) {
                return new PlayerImpulsePayload(
                        ByteBufCodecs.DOUBLE.decode(buf),
                        ByteBufCodecs.DOUBLE.decode(buf),
                        ByteBufCodecs.DOUBLE.decode(buf)
                );
            }

            @Override
            public void encode(ByteBuf buf, PlayerImpulsePayload p) {
                ByteBufCodecs.DOUBLE.encode(buf, p.dx);
                ByteBufCodecs.DOUBLE.encode(buf, p.dy);
                ByteBufCodecs.DOUBLE.encode(buf, p.dz);
            }
        };

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record LunarCollapsePayload(int slot, long start, double x, double z) implements CustomPacketPayload {
        static final Type<LunarCollapsePayload> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "lunar_collapse"));
        public static final StreamCodec<ByteBuf, LunarCollapsePayload> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.INT, LunarCollapsePayload::slot,
                StreamCodec.<ByteBuf, Long>of((buf, n) -> buf.writeLong(n), ByteBuf::readLong), LunarCollapsePayload::start,
                ByteBufCodecs.DOUBLE, LunarCollapsePayload::x, ByteBufCodecs.DOUBLE, LunarCollapsePayload::z,
                LunarCollapsePayload::new);

        @Override
        public Type<LunarCollapsePayload> type() { return TYPE; }
    }

    public static void sendLunarCollapse(ServerPlayer player, int slot, long start, double x, double z) {
        PacketDistributor.sendToPlayer(player, new LunarCollapsePayload(slot, start, x, z));
    }

    public record DashRequest(byte left, byte forward) implements CustomPacketPayload {
        public static final Type<DashRequest> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(
                AetherReforged.MOD_ID, "dash_request"));
        public static final StreamCodec<ByteBuf, DashRequest> CODEC = StreamCodec.composite(
                ByteBufCodecs.BYTE, DashRequest::left, ByteBufCodecs.BYTE, DashRequest::forward, DashRequest::new);
        @Override public Type<DashRequest> type() { return TYPE; }
    }

    public record DashSync(int playerId, int max, int cooldown, int debt, float dx, float dz) implements CustomPacketPayload {
        public static final Type<DashSync> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(
                AetherReforged.MOD_ID, "dash_sync"));
        public static final StreamCodec<ByteBuf, DashSync> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, DashSync::playerId, ByteBufCodecs.VAR_INT, DashSync::max,
                ByteBufCodecs.VAR_INT, DashSync::cooldown, ByteBufCodecs.VAR_INT, DashSync::debt,
                ByteBufCodecs.FLOAT, DashSync::dx, ByteBufCodecs.FLOAT, DashSync::dz, DashSync::new);
        @Override public Type<DashSync> type() { return TYPE; }
    }

    public static void requestDash(int left, int forward) {
        PacketDistributor.sendToServer(new DashRequest((byte) left, (byte) forward));
    }

    public static void syncDash(ServerPlayer player, int max, int cooldown, int debt, Vec3 motion) {
        var msg = new DashSync(player.getId(), max, cooldown, debt, (float) motion.x, (float) motion.z);
        if (motion.lengthSqr() > 0) PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, msg);
        else PacketDistributor.sendToPlayer(player, msg);
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("2");
        registrar.playToServer(DashRequest.TYPE, DashRequest.CODEC, (msg, ctx) ->
                ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer player)
                        net.xuwu.aetherreforged.combat.DawnwingDash.request(player, msg.left(), msg.forward());
                }));
        registrar.playToClient(DashSync.TYPE, DashSync.CODEC, (msg, ctx) ->
                ctx.enqueueWork(() -> net.xuwu.aetherreforged.client.DashClient.accept(msg)));
        registrar.playToClient(LunarCollapsePayload.TYPE, LunarCollapsePayload.STREAM_CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> LunarFinale.start(payload)));
        registrar.playToClient(BossHudSyncPayload.TYPE, BossHudSyncPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> ReforgedBossHud.applySync(payload)));
        registrar.playToClient(ArenaTelegraphPayload.TYPE, ArenaTelegraphPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> TelegraphRenderer.addTelegraph(payload)));
        // The registrar dispatches on the main thread in packet order, before the following respawn.
        registrar.playToClient(SeamlessTransferPayload.TYPE, SeamlessTransferPayload.STREAM_CODEC, (payload, ctx) ->
                SolarPortalClientHooks.onSeamlessTransferPacket(payload));
        registrar.playToClient(AstralRiftTransitionPayload.TYPE, AstralRiftTransitionPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> AstralRiftTransition.onPacket(payload)));
        registrar.playToClient(PlayerImpulsePayload.TYPE, PlayerImpulsePayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> TelegraphRenderer.applyPlayerImpulse(payload.dx(), payload.dy(), payload.dz())));
    }

    public static void sendPlayerImpulse(ServerPlayer player, double dx, double dy, double dz) {
        PacketDistributor.sendToPlayer(player, new PlayerImpulsePayload(dx, dy, dz));
    }

    public static void sendAstralRiftTransition(ServerPlayer player, boolean toLunar, net.minecraft.core.BlockPos riftPos, int openTicks) {
        PacketDistributor.sendToPlayer(player, new AstralRiftTransitionPayload(
                toLunar, riftPos.getX(), riftPos.getY(), riftPos.getZ(), openTicks));
    }

    public static void sendSeamlessTransfer(ServerPlayer player, int originX, int originZ, Vec3 vel, float yaw, float pitch) {
        PacketDistributor.sendToPlayer(player, new SeamlessTransferPayload(originX, originZ, vel.x, vel.y, vel.z, yaw, pitch));
    }

    public static void sendHudSync(ServerPlayer player, UUID bossId, boolean active, BossTheme theme, String bossName,
                                   float healthRatio, float secondaryRatio, String secondaryLabelKey,
                                   int phase, boolean staggered) {
        PacketDistributor.sendToPlayer(player, new BossHudSyncPayload(
                bossId.toString(), active, theme.id(), bossName,
                healthRatio, secondaryRatio, secondaryLabelKey, phase, staggered
        ));
    }

    public static void broadcastTelegraph(ServerLevel level, TelegraphKind kind, Vec3 start, Vec3 end,
                                          float radius, int durationTicks, int argbColor) {
        ArenaTelegraphPayload payload = new ArenaTelegraphPayload(
                kind.id(), start.x, start.y, start.z, end.x, end.y, end.z, radius, durationTicks, argbColor
        );
        PacketDistributor.sendToPlayersNear(level, null, start.x, start.y, start.z, 112.0, payload);
    }

    public static void broadcastCameraShake(ServerLevel level, Vec3 origin, float intensity, int durationTicks) {
        broadcastTelegraph(level, TelegraphKind.CAMERA_SHAKE, origin, origin, intensity, durationTicks, 0xFFFFFFFF);
    }

    public static void broadcastBlockShockwave(ServerLevel level, Vec3 origin, double startRadius, double maxRadius,
                                               double speed, double peakHeight, int debrisCount, int argbColor) {
        broadcastTelegraph(level, TelegraphKind.BLOCK_SHOCKWAVE,
                origin, new Vec3(startRadius, peakHeight, speed), (float) maxRadius, debrisCount, argbColor);
    }

    public static void broadcastExcaliburSlash(ServerLevel level, Vec3 origin, Vec3 forwardDir, float radius, int durationTicks) {
        broadcastTelegraph(level, TelegraphKind.EXCALIBUR_SLASH, origin, forwardDir, radius, durationTicks, 0xFFFFE85C);
    }

    public static void broadcastCrossSanctumGrid(ServerLevel level, Vec3 center, double angleRad, double spacing,
                                                 int warnTicks, float halfLen, int totalDurationTicks) {
        broadcastTelegraph(level, TelegraphKind.CROSS_SANCTUM_GRID,
                center, new Vec3(angleRad, spacing, warnTicks), halfLen, totalDurationTicks, 0xFFFFE67A);
    }

    public static void broadcastValkyrieSlash(ServerLevel level, Vec3 origin, Vec3 dirOrEnd,
                                              float radius, int durationTicks, int styleCode) {
        broadcastTelegraph(level, TelegraphKind.VALKYRIE_SLASH_ARC,
                origin, dirOrEnd, radius, durationTicks, styleCode);
    }
}
