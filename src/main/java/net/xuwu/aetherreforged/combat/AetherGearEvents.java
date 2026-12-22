package net.xuwu.aetherreforged.combat;

import com.aetherteam.aether.entity.projectile.dart.EnchantedDart;
import com.aetherteam.aether.entity.projectile.dart.GoldenDart;
import com.aetherteam.aether.entity.projectile.dart.PoisonDart;
import com.aetherteam.aether.entity.projectile.weapon.HammerProjectile;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.xuwu.aetherreforged.AetherReforged;
import com.aetherteam.aether.attachment.AetherDataAttachments;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

public final class AetherGearEvents {
    private AetherGearEvents() {}

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onAttributes(ItemAttributeModifierEvent event) {
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty()) return;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        boolean whistle = id.getNamespace().equals(AetherReforged.MOD_ID) && id.getPath().equals("seraph_whistle");
        if (!whistle && !id.getNamespace().equals("aether")) return;
        // Respect an explicit per-stack attribute override from a map or another mod.
        if (stack.getComponentsPatch().get(DataComponents.ATTRIBUTE_MODIFIERS) != null) return;
        if (whistle) {
            event.addModifier(Attributes.ATTACK_DAMAGE, add(Item.BASE_ATTACK_DAMAGE_ID, 7), EquipmentSlotGroup.MAINHAND);
            event.addModifier(Attributes.ATTACK_SPEED, add(Item.BASE_ATTACK_SPEED_ID, -2), EquipmentSlotGroup.MAINHAND);
            return;
        }
        double bonus = AetherGear.attackBonus(id.getPath());
        if (bonus != 0) {
            for (var entry : event.getModifiers()) {
                var original = entry.modifier();
                if (entry.attribute().equals(Attributes.ATTACK_DAMAGE) && entry.slot() == EquipmentSlotGroup.MAINHAND
                        && original.is(Item.BASE_ATTACK_DAMAGE_ID) && original.operation() == AttributeModifier.Operation.ADD_VALUE) {
                    event.replaceModifier(entry.attribute(), add(original.id(), original.amount() + bonus), entry.slot());
                    break;
                }
            }
            return;
        }
        var armor = AetherGear.armor(id.getPath());
        if (armor == null) return;
        var slot = EquipmentSlotGroup.bySlot(armor.slot());
        var key = ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "gear." + armor.slot().getName());
        boost(event, Attributes.ARMOR, slot, key, armor.armor());
        boost(event, Attributes.ARMOR_TOUGHNESS, slot, key, armor.toughness());
        if (armor.health() > 0) event.addModifier(Attributes.MAX_HEALTH, add(key, armor.health()), slot);
    }

    // Fold the bonus into the original armor line, retaining any third-party modifiers.
    private static void boost(ItemAttributeModifierEvent event, Holder<Attribute> attribute,
                              EquipmentSlotGroup slot, ResourceLocation key, int bonus) {
        if (bonus == 0) return;
        for (var entry : event.getModifiers()) {
            var mod = entry.modifier();
            if (entry.attribute().equals(attribute) && entry.slot() == slot
                    && mod.id().getNamespace().equals("minecraft") && mod.id().getPath().startsWith("armor.")
                    && mod.operation() == AttributeModifier.Operation.ADD_VALUE) {
                event.replaceModifier(attribute, add(mod.id(), mod.amount() + bonus), slot);
                return;
            }
        }
        event.addModifier(attribute, add(key, bonus), slot);
    }

    private static AttributeModifier add(ResourceLocation id, double value) {
        return new AttributeModifier(id, value, AttributeModifier.Operation.ADD_VALUE);
    }

    // Resolve the fired projectile itself. Switching hands after firing cannot change the bonus.
    @SubscribeEvent
    public static void onProjectile(LivingIncomingDamageEvent event) {
        if (event.getAmount() <= 0 || !(event.getSource().getDirectEntity() instanceof Projectile shot)
                || !(shot.getOwner() instanceof Player)) return;
        float scale;
        if (shot instanceof GoldenDart) scale = 1.75F;
        else if (shot instanceof PoisonDart) scale = 1.5F;
        else if (shot instanceof EnchantedDart) scale = 1.6F;
        else if (shot instanceof HammerProjectile) scale = 1.5F;
        else if (shot instanceof AbstractArrow arrow && isPhoenixArrow(arrow)) scale = 1.35F;
        else return;
        event.setAmount(event.getAmount() * scale);
    }

    private static boolean isPhoenixArrow(AbstractArrow arrow) {
        return arrow.hasData(AetherDataAttachments.PHOENIX_ARROW)
                && arrow.getData(AetherDataAttachments.PHOENIX_ARROW).isPhoenixArrow();
    }
}
