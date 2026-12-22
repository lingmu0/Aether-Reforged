package net.xuwu.aetherreforged.network;


import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.client.hud.ReforgedBossHud;
import net.xuwu.aetherreforged.client.vfx.AstralRiftTransition;
import net.xuwu.aetherreforged.client.vfx.LunarFinale;
import net.xuwu.aetherreforged.client.vfx.SolarPortalClientHooks;
import net.xuwu.aetherreforged.client.vfx.TelegraphRenderer;

import java.util.UUID;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.simple.SimpleChannel;

public final class ModNetworking {
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(AetherReforged.MOD_ID, "main"), () -> "4", "4"::equals, "4"::equals);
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
    ) {
        static BossHudSyncPayload decode(FriendlyByteBuf buf) {
                String uuid = buf.readUtf();
                boolean active = buf.readBoolean();
                int themeId = buf.readVarInt();
                String name = buf.readUtf();
                float hp = buf.readFloat();
                float sec = buf.readFloat();
                String secKey = buf.readUtf();
                int phase = buf.readVarInt();
                boolean staggered = buf.readBoolean();
                return new BossHudSyncPayload(uuid, active, themeId, name, hp, sec, secKey, phase, staggered);
            }

        static void encode(BossHudSyncPayload p, FriendlyByteBuf buf) {
                buf.writeUtf(p.bossUuid);
                buf.writeBoolean(p.active);
                buf.writeVarInt(p.themeId);
                buf.writeUtf(p.bossName);
                buf.writeFloat(p.healthRatio);
                buf.writeFloat(p.secondaryRatio);
                buf.writeUtf(p.secondaryLabelKey);
                buf.writeVarInt(p.phase);
                buf.writeBoolean(p.staggered);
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
    ) {
        static ArenaTelegraphPayload decode(FriendlyByteBuf buf) {
                int kindId = buf.readVarInt();
                double x = buf.readDouble();
                double y = buf.readDouble();
                double z = buf.readDouble();
                double ex = buf.readDouble();
                double ey = buf.readDouble();
                double ez = buf.readDouble();
                float radius = buf.readFloat();
                int duration = buf.readVarInt();
                int color = buf.readInt();
                return new ArenaTelegraphPayload(kindId, x, y, z, ex, ey, ez, radius, duration, color);
            }

        static void encode(ArenaTelegraphPayload p, FriendlyByteBuf buf) {
                buf.writeVarInt(p.kindId);
                buf.writeDouble(p.x);
                buf.writeDouble(p.y);
                buf.writeDouble(p.z);
                buf.writeDouble(p.endX);
                buf.writeDouble(p.endY);
                buf.writeDouble(p.endZ);
                buf.writeFloat(p.radius);
                buf.writeVarInt(p.durationTicks);
                buf.writeInt(p.argbColor);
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
    ) {
        public static SeamlessTransferPayload decode(FriendlyByteBuf buf) {
                return new SeamlessTransferPayload(
                        buf.readVarInt(),
                        buf.readVarInt(),
                        buf.readDouble(),
                        buf.readDouble(),
                        buf.readDouble(),
                        buf.readFloat(),
                        buf.readFloat()
                );
            }

        public static void encode(SeamlessTransferPayload p, FriendlyByteBuf buf) {
                buf.writeVarInt(p.slotOriginX);
                buf.writeVarInt(p.slotOriginZ);
                buf.writeDouble(p.velX);
                buf.writeDouble(p.velY);
                buf.writeDouble(p.velZ);
                buf.writeFloat(p.yaw);
                buf.writeFloat(p.pitch);
            }
    }

    public record AstralRiftTransitionPayload(boolean toLunar, int riftX, int riftY, int riftZ, int openTicks) {
        public static AstralRiftTransitionPayload decode(FriendlyByteBuf buf) {
            return new AstralRiftTransitionPayload(buf.readBoolean(), buf.readVarInt(), buf.readVarInt(),
                    buf.readVarInt(), buf.readVarInt());
        }

        public static void encode(AstralRiftTransitionPayload p, FriendlyByteBuf buf) {
            buf.writeBoolean(p.toLunar);
            buf.writeVarInt(p.riftX);
            buf.writeVarInt(p.riftY);
            buf.writeVarInt(p.riftZ);
            buf.writeVarInt(p.openTicks);
        }
    }

    public record PlayerImpulsePayload(double dx, double dy, double dz) {
        public static PlayerImpulsePayload decode(FriendlyByteBuf buf) {
            return new PlayerImpulsePayload(buf.readDouble(), buf.readDouble(), buf.readDouble());
        }

        public static void encode(PlayerImpulsePayload p, FriendlyByteBuf buf) {
            buf.writeDouble(p.dx);
            buf.writeDouble(p.dy);
            buf.writeDouble(p.dz);
        }
    }

    public record LunarCollapsePayload(int slot, long start, double x, double z) {
        public static LunarCollapsePayload decode(FriendlyByteBuf buf) {
            return new LunarCollapsePayload(buf.readInt(), buf.readLong(), buf.readDouble(), buf.readDouble());
        }

        public static void encode(LunarCollapsePayload p, FriendlyByteBuf buf) {
            buf.writeInt(p.slot).writeLong(p.start).writeDouble(p.x).writeDouble(p.z);
        }
    }

    public static void sendLunarCollapse(ServerPlayer player, int slot, long start, double x, double z) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new LunarCollapsePayload(slot, start, x, z));
    }

    public record DashRequest(byte left, byte forward) {
        static void encode(DashRequest request, FriendlyByteBuf buf) {
            buf.writeByte(request.left);
            buf.writeByte(request.forward);
        }
        static DashRequest decode(FriendlyByteBuf buf) {
            return new DashRequest(buf.readByte(), buf.readByte());
        }
    }

    public record DashSync(int playerId, int max, int cooldown, int debt, float dx, float dz) {
        static void encode(DashSync msg, FriendlyByteBuf buf) {
            buf.writeVarInt(msg.playerId);
            buf.writeVarInt(msg.max);
            buf.writeVarInt(msg.cooldown);
            buf.writeVarInt(msg.debt);
            buf.writeFloat(msg.dx);
            buf.writeFloat(msg.dz);
        }
        static DashSync decode(FriendlyByteBuf buf) {
            return new DashSync(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                    buf.readFloat(), buf.readFloat());
        }
    }

    public static void requestDash(int left, int forward) {
        CHANNEL.sendToServer(new DashRequest((byte) left, (byte) forward));
    }

    public static void syncDash(ServerPlayer player, int max, int cooldown, int debt, Vec3 motion) {
        var msg = new DashSync(player.getId(), max, cooldown, debt, (float) motion.x, (float) motion.z);
        if (motion.lengthSqr() > 0) CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), msg);
        else CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), msg);
    }

    public static void registerPayloads() {
        CHANNEL.messageBuilder(DashRequest.class, 6, NetworkDirection.PLAY_TO_SERVER)
                .encoder(DashRequest::encode).decoder(DashRequest::decode)
                .consumerMainThread((msg, ctx) -> {
                    ServerPlayer player = ctx.get().getSender();
                    if (player != null) net.xuwu.aetherreforged.combat.DawnwingDash.request(player, msg.left(), msg.forward());
                }).add();
        CHANNEL.messageBuilder(DashSync.class, 7, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(DashSync::encode).decoder(DashSync::decode)
                .consumerMainThread((msg, ctx) -> net.xuwu.aetherreforged.client.DashClient.accept(msg)).add();
        CHANNEL.messageBuilder(LunarCollapsePayload.class, 5, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(LunarCollapsePayload::encode).decoder(LunarCollapsePayload::decode)
                .consumerMainThread((msg, context) -> LunarFinale.start(msg)).add();
        CHANNEL.messageBuilder(BossHudSyncPayload.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(BossHudSyncPayload::encode).decoder(BossHudSyncPayload::decode)
                .consumerMainThread((msg, context) -> ReforgedBossHud.applySync(msg)).add();
        CHANNEL.messageBuilder(ArenaTelegraphPayload.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ArenaTelegraphPayload::encode).decoder(ArenaTelegraphPayload::decode)
                .consumerMainThread((msg, context) -> TelegraphRenderer.addTelegraph(msg)).add();
        CHANNEL.messageBuilder(SeamlessTransferPayload.class, 2, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SeamlessTransferPayload::encode).decoder(SeamlessTransferPayload::decode)
                .consumerMainThread((msg, context) -> SolarPortalClientHooks.onSeamlessTransferPacket(msg)).add();
        CHANNEL.messageBuilder(AstralRiftTransitionPayload.class, 3, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(AstralRiftTransitionPayload::encode).decoder(AstralRiftTransitionPayload::decode)
                .consumerMainThread((msg, context) -> AstralRiftTransition.onPacket(msg)).add();
        CHANNEL.messageBuilder(PlayerImpulsePayload.class, 4, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(PlayerImpulsePayload::encode).decoder(PlayerImpulsePayload::decode)
                .consumerMainThread((msg, context) -> TelegraphRenderer.applyPlayerImpulse(msg.dx(), msg.dy(), msg.dz())).add();
    }

    public static void sendPlayerImpulse(ServerPlayer player, double dx, double dy, double dz) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new PlayerImpulsePayload(dx, dy, dz));
    }

    public static void sendAstralRiftTransition(ServerPlayer player, boolean toLunar, net.minecraft.core.BlockPos riftPos, int openTicks) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new AstralRiftTransitionPayload(
                toLunar, riftPos.getX(), riftPos.getY(), riftPos.getZ(), openTicks));
    }

    public static void sendSeamlessTransfer(ServerPlayer player, int originX, int originZ, Vec3 vel, float yaw, float pitch) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new SeamlessTransferPayload(originX, originZ, vel.x, vel.y, vel.z, yaw, pitch));
    }

    public static void sendHudSync(ServerPlayer player, UUID bossId, boolean active, BossTheme theme, String bossName,
                                   float healthRatio, float secondaryRatio, String secondaryLabelKey,
                                   int phase, boolean staggered) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new BossHudSyncPayload(
                bossId.toString(), active, theme.id(), bossName,
                healthRatio, secondaryRatio, secondaryLabelKey, phase, staggered
        ));
    }

    public static void broadcastTelegraph(ServerLevel level, TelegraphKind kind, Vec3 start, Vec3 end,
                                          float radius, int durationTicks, int argbColor) {
        ArenaTelegraphPayload payload = new ArenaTelegraphPayload(
                kind.id(), start.x, start.y, start.z, end.x, end.y, end.z, radius, durationTicks, argbColor
        );
        CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(start.x, start.y, start.z, 112.0, level.dimension())), payload);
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
