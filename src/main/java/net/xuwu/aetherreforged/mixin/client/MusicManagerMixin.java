package net.xuwu.aetherreforged.mixin.client;

import com.aetherteam.aether.AetherConfig;
import com.aetherteam.aether.client.AetherMusicManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.MusicManager;
import net.minecraft.sounds.Music;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MusicManager.class)
abstract class MusicManagerMixin {
    @Shadow private int nextSongDelay;

    // Aether stops vanilla when taking ownership, but its sound filter permits
    // another instance with the same event ID. Guard the vanilla scheduler itself.
    @Inject(method = "startPlaying(Lnet/minecraft/sounds/Music;)V", at = @At("HEAD"), cancellable = true)
    private void reforged$deferVanillaMusic(Music music, CallbackInfo ci) {
        if (Minecraft.getInstance().level == null || AetherConfig.CLIENT.disable_music_manager.get()) return;
        if (AetherMusicManager.getCurrentMusic() != null) {
            nextSongDelay = 20;
            ci.cancel();
        }
    }

    @Inject(method = "stopPlaying()V", at = @At("TAIL"))
    private void reforged$repairDelay(CallbackInfo ci) {
        // stopPlaying adds 100 even when the playing sentinel was Integer.MAX_VALUE.
        if (nextSongDelay < 0) nextSongDelay = 100;
    }
}
