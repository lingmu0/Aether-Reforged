package net.xuwu.aetherreforged.item;

import com.aetherteam.aether.client.AetherSoundEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieFeatherBladeEntity;

public final class SeraphWhistleItem extends Item {
    public SeraphWhistleItem(Properties properties) { super(properties); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        if (level instanceof ServerLevel server) fire(server, player);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) { return 72000; }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.NONE; }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (level instanceof ServerLevel server && entity instanceof Player player) fire(server, player);
    }

    private void fire(ServerLevel level, Player player) {
        if (player.getCooldowns().isOnCooldown(this)) return;
        double speed = player.getAttributeValue(Attributes.ATTACK_SPEED);
        if (speed <= 0) return;
        var direction = player.getLookAngle().normalize();
        float damage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        var feather = new ValkyrieFeatherBladeEntity(level, player, player.getEyePosition().add(0, -.12, 0),
                direction.scale(3), damage);
        if (!level.addFreshEntity(feather)) return;
        // Carry the fraction between shots, e.g. 1.6 attacks/s alternates 12 and 13 ticks.
        var data = player.getPersistentData();
        String key = "aether_reforged:next_feather";
        long now = level.getGameTime();
        double carry = data.getDouble(key) - now;
        if (carry <= -1 || carry > 0) carry = 0;
        double interval = Math.max(1, 20 / speed) + carry;
        data.putDouble(key, now + interval);
        player.getCooldowns().addCooldown(this, Math.max(1, (int) Math.ceil(interval)));
        level.playSound(null, player.blockPosition(), AetherSoundEvents.ITEM_DART_SHOOTER_SHOOT.get(),
                SoundSource.PLAYERS, .62F, 1.28F + player.getRandom().nextFloat() * .14F);
    }
}
