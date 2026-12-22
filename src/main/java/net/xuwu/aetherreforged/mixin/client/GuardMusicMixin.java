package net.xuwu.aetherreforged.mixin.client;

import com.aetherteam.aether.AetherConfig;
import com.aetherteam.aether.client.AetherMusicManager;
import com.aetherteam.aether.client.AetherSoundEvents;
import com.aetherteam.aether.client.sound.MusicSoundInstance;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.Music;
import net.xuwu.aetherreforged.client.ClientEvents;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = AetherMusicManager.class, remap = false)
abstract class GuardMusicMixin {
    @Unique
    private static final Music reforged$guardTheme = new Music(AetherSoundEvents.MUSIC_BOSS_VALKYRIE_QUEEN, 0, 0, true);

    @Shadow @Final private static Minecraft minecraft;
    @Shadow private static SoundInstance currentMusic;
    @Shadow private static int nextSongDelay;
    @Shadow private static Integer fade;

    @Inject(method = "tick()V", at = @At("HEAD"))
    private static void reforged$recoverInterruptedFade(CallbackInfo ci) {
        if (fade == null) {
            return;
        }
        if (!(currentMusic instanceof MusicSoundInstance instance)) {
            fade = null;
            return;
        }
        Music music = AetherMusicManager.getSituationalMusic();
        boolean wantsBoss = music != null && AetherMusicManager.isAetherBossMusic(music);
        if (instance.isBossMusic() && wantsBoss) {
            // Aether's tick() skips fading when boss music returns mid-fade, leaving `fade` non-null forever
            // and preventing track switches (e.g. Guard gauntlet ending -> starting Valkyrie Queen within 2.5s).
            fade = null;
            if (music.getEvent().value().getLocation().equals(currentMusic.getLocation())) {
                instance.setVolume(1.0F);
            } else {
                minecraft.getSoundManager().stop(currentMusic);
                currentMusic = null;
                nextSongDelay = 0;
            }
        } else if (!instance.isBossMusic() && !wantsBoss) {
            // Symmetric recovery when ambient music started fading for a boss fight that aborted before fade completed.
            fade = null;
            instance.setVolume(1.0F);
        }
    }

    // Direct starts can otherwise overwrite the only reference to a still playing stream.
    @Inject(method = "startPlaying(Lnet/minecraft/sounds/Music;)V", at = @At("HEAD"))
    private static void reforged$releasePreviousTrack(Music music, CallbackInfo ci) {
        if (currentMusic != null) {
            minecraft.getSoundManager().stop(currentMusic);
            currentMusic = null;
        }
        fade = null;
    }

    @Inject(method = "stopPlaying()V", at = @At("TAIL"))
    private static void reforged$clearFadeOnStop(CallbackInfo ci) {
        if (nextSongDelay < 0) nextSongDelay = 100;
        fade = null;
    }

    @Inject(method = "getSituationalMusic()Lnet/minecraft/sounds/Music;", at = @At("RETURN"), cancellable = true)
    private static void reforged$guardMusic(CallbackInfoReturnable<Music> cir) {
        Music selected = cir.getReturnValue();
        if ((selected == null || !AetherMusicManager.isAetherBossMusic(selected))
                && ClientEvents.inGuardGauntlet() && !AetherConfig.CLIENT.disable_aether_boss_music.get()) {
            cir.setReturnValue(reforged$guardTheme);
        }
    }
}
