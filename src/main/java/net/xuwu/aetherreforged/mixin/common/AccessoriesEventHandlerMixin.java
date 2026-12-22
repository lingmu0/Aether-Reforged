package net.xuwu.aetherreforged.mixin.common;

import io.wispforest.accessories.impl.AccessoriesEventHandler;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.xuwu.aetherreforged.compat.AccessoryMode;
import net.xuwu.aetherreforged.compat.curios.AetherCuriosBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(value = AccessoriesEventHandler.class, remap = false)
public abstract class AccessoriesEventHandlerMixin {
    @Inject(
            method = "attemptEquipFromUse(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResultHolder;",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void aetherReforged$deferRightClickEquipToCurios(
            Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) {
        if (!AccessoryMode.enabled()) return;
        ItemStack stack = player.getItemInHand(hand);
        if (AetherCuriosBridge.isAetherAccessory(stack)) {
            cir.setReturnValue(InteractionResultHolder.pass(stack));
        }
    }

    @Inject(
            method = "attemptEquipOnEntity(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/world/InteractionResult;",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void aetherReforged$deferEntityEquipToCurios(
            Player player, InteractionHand hand, Entity entity, CallbackInfoReturnable<InteractionResult> cir) {
        if (!AccessoryMode.enabled()) return;
        if (AetherCuriosBridge.isAetherAccessory(player.getItemInHand(hand))) {
            cir.setReturnValue(InteractionResult.PASS);
        }
    }

    @Inject(
            method = "getTooltipData(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Ljava/util/List;Lnet/minecraft/world/item/Item$TooltipContext;Lnet/minecraft/world/item/TooltipFlag;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void aetherReforged$suppressDuplicateAccessoriesTooltip(
            LivingEntity entity, ItemStack stack, List<Component> tooltip,
            Item.TooltipContext tooltipContext, TooltipFlag tooltipFlag, CallbackInfo ci) {
        if (!AccessoryMode.enabled()) return;
        if (AetherCuriosBridge.isAetherAccessory(stack)) {
            ci.cancel();
        }
    }
}
