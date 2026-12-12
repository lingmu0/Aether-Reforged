package net.xuwu.aetherreforged.mixin.client;

import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LightTexture.class)
public interface LightTextureAccessor {
    @Accessor("updateLightTexture")
    void aetherreforged$markDirty(boolean dirty);

    @Accessor("blockLightRedFlicker")
    float aetherreforged$getBlockLightRedFlicker();
}
