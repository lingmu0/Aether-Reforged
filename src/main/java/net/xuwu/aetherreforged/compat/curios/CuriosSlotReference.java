package net.xuwu.aetherreforged.compat.curios;

import io.wispforest.accessories.api.slot.SlotReference;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.SlotResult;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

import javax.annotation.Nullable;
import java.util.Optional;

/**
 * Encodes a Curios {@link SlotContext} into a standard {@link SlotReference} (via a valid
 * ResourceLocation-safe slotName prefix) so sealed Accessories {@code SlotReference} instances
 * seamlessly read, mutate, and break items directly inside Curios slots.
 */
public final class CuriosSlotReference {
    private static final String PREFIX = "aether_reforged_curios/";
    private static final String ACTIVE_PREFIX = PREFIX + "active/";
    private static final String COSMETIC_PREFIX = PREFIX + "cosmetic/";

    private CuriosSlotReference() {}

    public static SlotReference of(SlotContext slotContext) {
        return SlotReference.of(slotContext.entity(), encodeSlotName(slotContext), slotContext.index());
    }

    public static SlotReference of(SlotResult result) {
        return of(result.slotContext());
    }

    public static String encodeSlotName(SlotContext slotContext) {
        return (slotContext.cosmetic() ? COSMETIC_PREFIX : ACTIVE_PREFIX) + slotContext.identifier();
    }

    public static boolean isCuriosSlotName(@Nullable String slotName) {
        return slotName != null && slotName.startsWith(PREFIX);
    }

    public static Optional<SlotContext> decode(@Nullable SlotReference reference) {
        if (reference == null || !isCuriosSlotName(reference.slotName())) {
            return Optional.empty();
        }
        String raw = reference.slotName();
        boolean cosmetic = raw.startsWith(COSMETIC_PREFIX);
        String identifier = cosmetic ? raw.substring(COSMETIC_PREFIX.length()) : raw.substring(ACTIVE_PREFIX.length());
        return Optional.of(new SlotContext(identifier, reference.entity(), reference.slot(), cosmetic, true));
    }

    @Nullable
    public static ItemStack getStack(SlotReference reference) {
        Optional<SlotContext> ctxOpt = decode(reference);
        if (ctxOpt.isEmpty()) {
            return null;
        }
        SlotContext ctx = ctxOpt.get();
        IDynamicStackHandler handler = resolveHandler(ctx);
        if (handler != null && ctx.index() >= 0 && ctx.index() < handler.getSlots()) {
            return handler.getStackInSlot(ctx.index());
        }
        return ItemStack.EMPTY;
    }

    public static boolean setStack(SlotReference reference, ItemStack newStack) {
        Optional<SlotContext> ctxOpt = decode(reference);
        if (ctxOpt.isEmpty()) {
            return false;
        }
        SlotContext ctx = ctxOpt.get();
        IDynamicStackHandler handler = resolveHandler(ctx);
        if (handler != null && ctx.index() >= 0 && ctx.index() < handler.getSlots()) {
            handler.setStackInSlot(ctx.index(), newStack);
            return true;
        }
        return false;
    }

    public static boolean tryBroadcastBreak(SlotReference reference) {
        Optional<SlotContext> ctxOpt = decode(reference);
        if (ctxOpt.isEmpty()) {
            return false;
        }
        SlotContext ctx = ctxOpt.get();
        if (ctx.entity() != null) {
            CuriosApi.broadcastCurioBreakEvent(ctx);
        }
        return true;
    }

    @Nullable
    private static IDynamicStackHandler resolveHandler(SlotContext ctx) {
        LivingEntity entity = ctx.entity();
        if (entity == null) {
            return null;
        }
        return CuriosApi.getCuriosInventory(entity)
                .flatMap(inv -> inv.getStacksHandler(ctx.identifier()))
                .map(stacks -> ctx.cosmetic() ? stacks.getCosmeticStacks() : stacks.getStacks())
                .orElse(null);
    }
}
