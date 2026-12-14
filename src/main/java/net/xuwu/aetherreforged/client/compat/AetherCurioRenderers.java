package net.xuwu.aetherreforged.client.compat;

import com.aetherteam.aether.attachment.AetherDataAttachments;
import com.aetherteam.aether.client.renderer.accessory.GlovesRenderer;
import com.aetherteam.aether.client.renderer.accessory.PendantRenderer;
import com.aetherteam.aether.client.renderer.accessory.ShieldOfRepulsionRenderer;
import com.aetherteam.aether.item.accessories.gloves.GlovesItem;
import com.aetherteam.aether.item.accessories.miscellaneous.ShieldOfRepulsionItem;
import com.aetherteam.aether.item.accessories.pendant.PendantItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RenderArmEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.xuwu.aetherreforged.compat.curios.CuriosSlotReference;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.client.CuriosRendererRegistry;
import top.theillusivec4.curios.api.client.ICurioRenderer;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;
import top.theillusivec4.curios.common.network.client.CPacketOpenCurios;

import java.util.Optional;
import java.util.function.Predicate;

/**
 * Registers Curios 3D renderers and first-person arm renderers for Aether Gloves, Pendants, and
 * the Shield of Repulsion (Aether Capes render via {@link com.aetherteam.aether.mixin.AetherMixinHooks#isCapeVisible}).
 */
public final class AetherCurioRenderers {
    private static GlovesRenderer firstPersonGloves;
    private static ShieldOfRepulsionRenderer firstPersonShield;

    private AetherCurioRenderers() {}

    public static boolean openCuriosScreen() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null
                && mc.getConnection() != null
                && mc.getOverlay() == null
                && mc.screen == null) {
            PacketDistributor.sendToServer(new CPacketOpenCurios(ItemStack.EMPTY));
            return true;
        }
        return false;
    }

    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            for (Item item : BuiltInRegistries.ITEM) {
                if (item instanceof GlovesItem) {
                    CuriosRendererRegistry.register(item, GlovesCurioRenderer::new);
                } else if (item instanceof PendantItem) {
                    CuriosRendererRegistry.register(item, PendantCurioRenderer::new);
                } else if (item instanceof ShieldOfRepulsionItem) {
                    CuriosRendererRegistry.register(item, ShieldCurioRenderer::new);
                }
            }
        });
    }

    public static void onRenderArm(RenderArmEvent event) {
        AbstractClientPlayer player = event.getPlayer();
        if (player == null || player.isInvisible()) {
            return;
        }
        if (player.getData(AetherDataAttachments.AETHER_PLAYER).isWearingInvisibilityCloak()) {
            return;
        }
        Optional<ICuriosItemHandler> curiosOpt = CuriosApi.getCuriosInventory(player);
        if (curiosOpt.isEmpty()) {
            return;
        }
        ICuriosItemHandler curios = curiosOpt.get();

        ItemStack gloves = findFirstVisibleStack(curios, s -> s.getItem() instanceof GlovesItem);
        if (!gloves.isEmpty()) {
            EntityRenderer<? super AbstractClientPlayer> rawRenderer =
                    Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player);
            if (rawRenderer instanceof PlayerRenderer playerRenderer) {
                if (firstPersonGloves == null) {
                    firstPersonGloves = new GlovesRenderer();
                }
                firstPersonGloves.renderFirstPerson(
                        gloves, event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight(),
                        player, playerRenderer.getModel(), event.getArm());
            }
        }

        ItemStack shield = findFirstVisibleStack(curios, s -> s.getItem() instanceof ShieldOfRepulsionItem);
        if (!shield.isEmpty()) {
            if (firstPersonShield == null) {
                firstPersonShield = new ShieldOfRepulsionRenderer();
            }
            firstPersonShield.renderFirstPerson(
                    shield, event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight(),
                    player, event.getArm());
        }
    }

    private static ItemStack findFirstVisibleStack(ICuriosItemHandler curios, Predicate<ItemStack> predicate) {
        for (ICurioStacksHandler stacks : curios.getCurios().values()) {
            IDynamicStackHandler active = stacks.getStacks();
            IDynamicStackHandler cosmetic = stacks.getCosmeticStacks();
            var renders = stacks.getRenders();
            int count = stacks.getSlots();
            for (int i = 0; i < count; i++) {
                boolean visible = i < renders.size() ? renders.get(i) : true;
                if (!visible) continue;
                ItemStack cosmeticStack = i < cosmetic.getSlots() ? cosmetic.getStackInSlot(i) : ItemStack.EMPTY;
                if (!cosmeticStack.isEmpty() && predicate.test(cosmeticStack)) {
                    return cosmeticStack;
                }
                ItemStack activeStack = i < active.getSlots() ? active.getStackInSlot(i) : ItemStack.EMPTY;
                if (!activeStack.isEmpty() && predicate.test(activeStack)) {
                    return activeStack;
                }
            }
        }
        return ItemStack.EMPTY;
    }

    private static final class GlovesCurioRenderer implements ICurioRenderer {
        private final GlovesRenderer delegate = new GlovesRenderer();

        @Override
        public <T extends LivingEntity, M extends EntityModel<T>> void render(
                ItemStack stack, SlotContext slotContext, PoseStack poseStack,
                RenderLayerParent<T, M> renderLayerParent, MultiBufferSource bufferSource,
                int light, float limbSwing, float limbSwingAmount, float partialTicks,
                float ageInTicks, float netHeadYaw, float headPitch) {
            delegate.render(stack, CuriosSlotReference.of(slotContext), poseStack,
                    renderLayerParent.getModel(), bufferSource, light, limbSwing, limbSwingAmount,
                    partialTicks, ageInTicks, netHeadYaw, headPitch);
        }
    }

    private static final class PendantCurioRenderer implements ICurioRenderer {
        private final PendantRenderer delegate = new PendantRenderer();

        @Override
        public <T extends LivingEntity, M extends EntityModel<T>> void render(
                ItemStack stack, SlotContext slotContext, PoseStack poseStack,
                RenderLayerParent<T, M> renderLayerParent, MultiBufferSource bufferSource,
                int light, float limbSwing, float limbSwingAmount, float partialTicks,
                float ageInTicks, float netHeadYaw, float headPitch) {
            delegate.render(stack, CuriosSlotReference.of(slotContext), poseStack,
                    renderLayerParent.getModel(), bufferSource, light, limbSwing, limbSwingAmount,
                    partialTicks, ageInTicks, netHeadYaw, headPitch);
        }
    }

    private static final class ShieldCurioRenderer implements ICurioRenderer {
        private final ShieldOfRepulsionRenderer delegate = new ShieldOfRepulsionRenderer();

        @Override
        public <T extends LivingEntity, M extends EntityModel<T>> void render(
                ItemStack stack, SlotContext slotContext, PoseStack poseStack,
                RenderLayerParent<T, M> renderLayerParent, MultiBufferSource bufferSource,
                int light, float limbSwing, float limbSwingAmount, float partialTicks,
                float ageInTicks, float netHeadYaw, float headPitch) {
            delegate.render(stack, CuriosSlotReference.of(slotContext), poseStack,
                    renderLayerParent.getModel(), bufferSource, light, limbSwing, limbSwingAmount,
                    partialTicks, ageInTicks, netHeadYaw, headPitch);
        }
    }
}
