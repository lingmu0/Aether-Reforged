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
import com.aetherteam.aether.capability.arrow.PhoenixArrow;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraftforge.event.ItemAttributeModifierEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.UUID;

public final class AetherGearEvents {
    private AetherGearEvents() {}

    // Vanilla 1.20.1 main-hand UUIDs keep the displayed total and vanilla base damage calculation.
    private static final UUID ATTACK = UUID.fromString("CB3F55D3-645C-4F38-A497-9C13A33DB5CF");
    private static final UUID SPEED = UUID.fromString("FA233E1C-4180-4865-B01B-BCCE9785ACA3");

    private static final EnumMap<EquipmentSlot, UUID> SLOT_IDS = new EnumMap<>(EquipmentSlot.class);
    static {
        for (var slot : EquipmentSlot.values()) {
            String key = AetherReforged.MOD_ID + ":gear." + slot.getName();
            SLOT_IDS.put(slot, UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onAttributes(ItemAttributeModifierEvent event) {
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty() || (stack.hasTag() && stack.getTag().contains("AttributeModifiers"))) return;
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (id == null) return;
        if (event.getSlotType() == EquipmentSlot.MAINHAND && id.getNamespace().equals(AetherReforged.MOD_ID)
                && id.getPath().equals("seraph_whistle")) {
            event.addModifier(Attributes.ATTACK_DAMAGE, add(ATTACK, 7));
            event.addModifier(Attributes.ATTACK_SPEED, add(SPEED, -2));
            return;
        }
        if (!id.getNamespace().equals("aether")) return;
        if (event.getSlotType() == EquipmentSlot.MAINHAND) {
            double bonus = AetherGear.attackBonus(id.getPath());
            if (bonus == 0) return;
            for (var original : event.getModifiers().get(Attributes.ATTACK_DAMAGE)) {
                if (original.getId().equals(ATTACK) && original.getOperation() == AttributeModifier.Operation.ADDITION) {
                    event.removeModifier(Attributes.ATTACK_DAMAGE, original);
                    event.addModifier(Attributes.ATTACK_DAMAGE, add(ATTACK, original.getAmount() + bonus));
                    break;
                }
            }
            return;
        }
        var armor = AetherGear.armor(id.getPath());
        if (armor == null || event.getSlotType() != armor.slot()) return;
        UUID key = SLOT_IDS.get(armor.slot());
        boost(event, Attributes.ARMOR, key, armor.armor());
        boost(event, Attributes.ARMOR_TOUGHNESS, key, armor.toughness());
        if (armor.health() > 0) event.addModifier(Attributes.MAX_HEALTH, add(key, armor.health()));
    }

    // Fold the bonus into the original armor line, retaining any third-party modifiers.
    private static void boost(ItemAttributeModifierEvent event, Attribute attribute, UUID key, int bonus) {
        if (bonus == 0) return;
        for (var mod : event.getModifiers().get(attribute)) {
            if (mod.getOperation() == AttributeModifier.Operation.ADDITION
                    && event.getOriginalModifiers().containsEntry(attribute, mod)) {
                event.removeModifier(attribute, mod);
                event.addModifier(attribute, add(mod.getId(), mod.getAmount() + bonus));
                return;
            }
        }
        event.addModifier(attribute, add(key, bonus));
    }

    private static AttributeModifier add(UUID id, double value) {
        return new AttributeModifier(id, "Aether Reforged equipment", value, AttributeModifier.Operation.ADDITION);
    }

    // Resolve the fired projectile itself. Switching hands after firing cannot change the bonus.
    @SubscribeEvent
    public static void onProjectile(LivingHurtEvent event) {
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
        return PhoenixArrow.get(arrow).map(PhoenixArrow::isPhoenixArrow).orElse(false);
    }
}
