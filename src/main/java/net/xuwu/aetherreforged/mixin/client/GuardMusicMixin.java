package net.xuwu.aetherreforged.mixin.client;

import com.aetherteam.aether.AetherConfig;
import com.aetherteam.aether.client.AetherMusicManager;
import com.aetherteam.aether.client.AetherSoundEvents;
import net.minecraft.sounds.Music;
import net.xuwu.aetherreforged.client.ClientEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = AetherMusicManager.class, remap = false)
abstract class GuardMusicMixin {
    @Unique
    private static final java.util.function.Supplier<Music> reforged$guardTheme = com.google.common.base.Suppliers.memoize(() -> new Music(AetherSoundEvents.MUSIC_BOSS_VALKYRIE_QUEEN.getHolder().orElseThrow(), 0, 0, true));

    @Inject(method = "getSituationalMusic()Lnet/minecraft/sounds/Music;", at = @At("RETURN"), cancellable = true)
    private static void reforged$guardMusic(CallbackInfoReturnable<Music> cir) {
        Music selected = cir.getReturnValue();
        if ((selected == null || !AetherMusicManager.isAetherBossMusic(selected))
                && ClientEvents.inGuardGauntlet() && !AetherConfig.CLIENT.disable_aether_boss_music.get()) {
            cir.setReturnValue(reforged$guardTheme.get());
        }
    }
}
