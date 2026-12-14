package net.xuwu.aetherreforged.client.vfx;

import net.xuwu.aetherreforged.AetherReforged;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;

/** Both Oculus and Iris expose IrisApi v0. No hard dependency on either mod. */
final class SolarShaderBridge {
    private record Api(Object instance, Method enabled, Method shadows) {}
    private static Api api = lookup();

    private static Api lookup() {
        try {
            Class<?> type = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            return new Api(type.getMethod("getInstance").invoke(null),
                    type.getMethod("isShaderPackInUse"), type.getMethod("isRenderingShadowPass"));
        } catch (ClassNotFoundException absent) {
            return null;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
            AetherReforged.LOGGER.warn("Solar Sanctum: shader API unavailable", error);
            return null;
        }
    }

    static boolean enabled() {
        return api != null && query(api.enabled());
    }

    static boolean shadowPass() {
        return api != null && query(api.shadows());
    }

    // The preview bypasses the regular chunk compiler. Supply the material
    // metadata it would normally put in the extended terrain vertex format.
    // Resolve the optional interface once per mesh, never per block or frame.
    static Materials materials() {
        if (api == null) return null;
        try {
            Class<?> settings = Class.forName("net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings");
            Object instance = settings.getField("INSTANCE").get(null);
            if (!(settings.getMethod("getBlockStateIds").invoke(instance) instanceof Object2IntMap<?> ids)) return null;
            Class<?> type = Class.forName("net.irisshaders.iris.vertices.BlockSensitiveBufferBuilder");
            var lookup = MethodHandles.publicLookup();
            return new Materials(ids, type, lookup.unreflect(type.getMethod("beginBlock",
                    int.class, byte.class, byte.class, int.class, int.class, int.class)), lookup.unreflect(type.getMethod("endBlock")));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException unavailable) {
            AetherReforged.LOGGER.debug("Solar Sanctum: no extended terrain materials", unavailable);
            return null;
        }
    }

    record Materials(Object2IntMap<?> ids, Class<?> type, MethodHandle beginBlock, MethodHandle endBlock) {
        void begin(Object buffer, BlockState state, BlockPos pos, boolean fluid) {
            if (!type.isInstance(buffer)) return;
            try {
                // Preview vertices are arena-local, not section-local. Mid-block
                // offsets must use that same coordinate space.
                beginBlock.invoke(buffer, ids.getInt(state), (byte) (fluid ? 1 : 0), (byte) state.getLightEmission(),
                        pos.getX(), pos.getY(), pos.getZ());
            } catch (Throwable cause) {
                throw new IllegalStateException("Cannot set preview block material", cause);
            }
        }

        void end(Object buffer) {
            if (!type.isInstance(buffer)) return;
            try {
                endBlock.invoke(buffer);
            } catch (Throwable cause) {
                throw new IllegalStateException("Cannot finish preview block material", cause);
            }
        }
    }

    private static boolean query(Method method) {
        try {
            return Boolean.TRUE.equals(method.invoke(api.instance()));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
            api = null;
            AetherReforged.LOGGER.warn("Solar Sanctum: disabling shader API bridge", error);
            return false;
        }
    }
}
