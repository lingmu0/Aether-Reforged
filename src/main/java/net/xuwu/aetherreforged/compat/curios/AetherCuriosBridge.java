package net.xuwu.aetherreforged.compat.curios;

import com.aetherteam.aether.AetherTags;
import com.aetherteam.aether.item.AetherItems;
import com.aetherteam.aether.item.accessories.AccessoryItem;
import com.aetherteam.aether.item.accessories.cape.CapeItem;
import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import io.wispforest.accessories.api.AccessoriesCapability;
import io.wispforest.accessories.api.AccessoriesContainer;
import io.wispforest.accessories.api.SoundEventData;
import io.wispforest.accessories.api.attributes.AccessoryAttributeBuilder;
import io.wispforest.accessories.api.events.extra.AllowWalkingOnSnow;
import io.wispforest.accessories.api.events.extra.PiglinNeutralInducer;
import io.wispforest.accessories.api.slot.SlotEntryReference;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.SlotResult;
import top.theillusivec4.curios.api.type.capability.ICurio;
import top.theillusivec4.curios.api.type.capability.ICurioItem;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Migrates all Aether accessories onto Curios:
 * - Registers an {@link ICurioItem} adapter for every {@link AccessoryItem}
 * - Bridges {@link com.aetherteam.aether.item.EquipmentUtil} & cape visibility queries to Curios
 * - Auto-migrates any Aether accessories saved in legacy Accessories slots into Curios on player login
 */
public final class AetherCuriosBridge {
    private AetherCuriosBridge() {}

    public static boolean isAetherAccessory(ItemStack stack) {
        return !stack.isEmpty()
                && (stack.getItem() instanceof AccessoryItem || stack.is(AetherTags.Items.ACCESSORIES));
    }

    public static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            for (Item item : BuiltInRegistries.ITEM) {
                if (item instanceof AccessoryItem accessory) {
                    CuriosApi.registerCurio(item, new AetherCurioItem(accessory));
                }
            }
        });
    }

    public static Optional<SlotEntryReference> findFirstInCurios(LivingEntity entity, Predicate<ItemStack> predicate) {
        Optional<ICuriosItemHandler> opt = CuriosApi.getCuriosInventory(entity);
        if (opt.isEmpty()) {
            return Optional.empty();
        }
        Optional<SlotResult> found = opt.get().findFirstCurio(predicate);
        return found.map(result -> new SlotEntryReference(CuriosSlotReference.of(result), result.stack()));
    }

    public static List<SlotEntryReference> findAllInCurios(LivingEntity entity, Item item) {
        Optional<ICuriosItemHandler> opt = CuriosApi.getCuriosInventory(entity);
        if (opt.isEmpty()) {
            return List.of();
        }
        List<SlotResult> results = opt.get().findCurios(item);
        if (results.isEmpty()) {
            return List.of();
        }
        List<SlotEntryReference> wrapped = new ArrayList<>(results.size());
        for (SlotResult result : results) {
            wrapped.add(new SlotEntryReference(CuriosSlotReference.of(result), result.stack()));
        }
        return wrapped;
    }

    public static ItemStack findVisibleCapeInCurios(LivingEntity entity) {
        Optional<ICuriosItemHandler> opt = CuriosApi.getCuriosInventory(entity);
        if (opt.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ICuriosItemHandler handler = opt.get();
        ItemStack back = findVisibleCapeInSlot(handler, "back");
        if (!back.isEmpty()) {
            return back;
        }
        for (String slotId : handler.getCurios().keySet()) {
            if ("back".equals(slotId)) continue;
            ItemStack other = findVisibleCapeInSlot(handler, slotId);
            if (!other.isEmpty()) {
                return other;
            }
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack findVisibleCapeInSlot(ICuriosItemHandler handler, String slotId) {
        Optional<ICurioStacksHandler> stacksOpt = handler.getStacksHandler(slotId);
        if (stacksOpt.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ICurioStacksHandler stacks = stacksOpt.get();
        int count = stacks.getSlots();
        IDynamicStackHandler active = stacks.getStacks();
        IDynamicStackHandler cosmetic = stacks.getCosmeticStacks();
        var renders = stacks.getRenders();
        for (int i = 0; i < count; i++) {
            boolean visible = i < renders.size() ? renders.get(i) : true;
            if (!visible) continue;
            ItemStack cosmeticStack = i < cosmetic.getSlots() ? cosmetic.getStackInSlot(i) : ItemStack.EMPTY;
            if (!cosmeticStack.isEmpty() && cosmeticStack.getItem() instanceof CapeItem) {
                return cosmeticStack;
            }
            ItemStack activeStack = i < active.getSlots() ? active.getStackInSlot(i) : ItemStack.EMPTY;
            if (!activeStack.isEmpty() && activeStack.getItem() instanceof CapeItem) {
                return activeStack;
            }
        }
        return ItemStack.EMPTY;
    }

    /**
     * Moves any Aether accessories left in legacy Accessories slots on older worlds into Curios
     * (or safely back into the player's inventory if Curios slots are full).
     */
    public static void migrateLegacyAccessories(ServerPlayer player) {
        AccessoriesCapability legacyCap = AccessoriesCapability.get(player);
        if (legacyCap == null) {
            return;
        }
        ICuriosItemHandler curios = CuriosApi.getCuriosInventory(player).orElse(null);
        for (Map.Entry<String, AccessoriesContainer> entry : legacyCap.getContainers().entrySet()) {
            AccessoriesContainer container = entry.getValue();
            migrateContainer(player, curios, container.getAccessories(), false);
            migrateContainer(player, curios, container.getCosmeticAccessories(), true);
        }
    }

    private static void migrateContainer(ServerPlayer player, ICuriosItemHandler curios,
                                         net.minecraft.world.Container container, boolean cosmetic) {
        if (container == null) return;
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack stack = container.getItem(i);
            if (!isAetherAccessory(stack)) continue;
            ItemStack copy = stack.copy();
            container.setItem(i, ItemStack.EMPTY);
            if (!tryPlaceInCurios(curios, copy, cosmetic)) {
                player.getInventory().placeItemBackInInventory(copy);
            }
        }
    }

    private static boolean tryPlaceInCurios(ICuriosItemHandler curios, ItemStack stack, boolean cosmetic) {
        if (curios == null) return false;
        String[] candidates = candidateCurioSlots(stack);
        for (String slotId : candidates) {
            Optional<ICurioStacksHandler> opt = curios.getStacksHandler(slotId);
            if (opt.isEmpty()) continue;
            IDynamicStackHandler target = cosmetic ? opt.get().getCosmeticStacks() : opt.get().getStacks();
            for (int i = 0; i < target.getSlots(); i++) {
                if (target.getStackInSlot(i).isEmpty()) {
                    target.setStackInSlot(i, stack);
                    return true;
                }
            }
        }
        return false;
    }

    private static String[] candidateCurioSlots(ItemStack stack) {
        if (stack.is(AetherTags.Items.ACCESSORIES_GLOVES)) return new String[]{"hands"};
        if (stack.is(AetherTags.Items.ACCESSORIES_PENDANTS)) return new String[]{"necklace"};
        if (stack.is(AetherTags.Items.ACCESSORIES_RINGS)) return new String[]{"ring"};
        if (stack.is(AetherTags.Items.ACCESSORIES_CAPES)) return new String[]{"back"};
        if (stack.is(AetherTags.Items.ACCESSORIES_SHIELDS)) return new String[]{"body", "charm"};
        return new String[]{"charm"};
    }

    private static final class AetherCurioItem implements ICurioItem {
        private final AccessoryItem accessory;

        private AetherCurioItem(AccessoryItem accessory) {
            this.accessory = accessory;
        }

        @Override
        public void curioTick(SlotContext slotContext, ItemStack stack) {
            accessory.tick(stack, CuriosSlotReference.of(slotContext));
        }

        @Override
        public void onEquip(SlotContext slotContext, ItemStack prevStack, ItemStack stack) {
            accessory.onEquip(stack, CuriosSlotReference.of(slotContext));
        }

        @Override
        public void onUnequip(SlotContext slotContext, ItemStack newStack, ItemStack stack) {
            accessory.onUnequip(stack, CuriosSlotReference.of(slotContext));
        }

        @Override
        public Multimap<Holder<Attribute>, AttributeModifier> getAttributeModifiers(
                SlotContext slotContext, ResourceLocation id, ItemStack stack) {
            var ref = CuriosSlotReference.of(slotContext);
            AccessoryAttributeBuilder builder = new AccessoryAttributeBuilder(ref);
            accessory.getDynamicModifiers(stack, ref, builder);
            Multimap<Holder<Attribute>, AttributeModifier> raw = builder.getAttributeModifiers(false);
            if (raw.isEmpty()) {
                return raw;
            }
            Multimap<Holder<Attribute>, AttributeModifier> result = LinkedHashMultimap.create();
            int idx = 0;
            for (Map.Entry<Holder<Attribute>, AttributeModifier> entry : raw.entries()) {
                AttributeModifier mod = entry.getValue();
                ResourceLocation uniqueId = ResourceLocation.fromNamespaceAndPath(
                        mod.id().getNamespace(),
                        mod.id().getPath() + "_" + slotContext.identifier() + "_" + slotContext.index() + (idx > 0 ? "_" + idx : ""));
                result.put(entry.getKey(), new AttributeModifier(uniqueId, mod.amount(), mod.operation()));
                idx++;
            }
            return result;
        }

        @Override
        public ICurio.SoundInfo getEquipSound(SlotContext slotContext, ItemStack stack) {
            SoundEventData data = accessory.getEquipSound(stack, CuriosSlotReference.of(slotContext));
            if (data != null) {
                return new ICurio.SoundInfo(data.event().value(), data.volume(), data.pitch());
            }
            return ICurioItem.super.getEquipSound(slotContext, stack);
        }

        @Override
        public boolean canEquipFromUse(SlotContext slotContext, ItemStack stack) {
            return accessory.canEquipFromUse(stack);
        }

        @Override
        public boolean makesPiglinsNeutral(SlotContext slotContext, ItemStack stack) {
            return accessory instanceof PiglinNeutralInducer
                    || stack.is(AetherItems.GOLDEN_GLOVES)
                    || stack.is(AetherItems.GOLDEN_RING)
                    || stack.is(AetherItems.GOLDEN_PENDANT);
        }

        @Override
        public boolean canWalkOnPowderedSnow(SlotContext slotContext, ItemStack stack) {
            return accessory instanceof AllowWalkingOnSnow;
        }
    }
}
