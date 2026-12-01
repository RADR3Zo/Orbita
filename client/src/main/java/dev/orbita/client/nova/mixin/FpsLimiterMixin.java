package dev.orbita.client.nova.mixin;

import com.mojang.blaze3d.platform.FramerateLimitTracker;
import dev.orbita.client.nova.module.BackgroundFps;
import dev.orbita.client.nova.module.UnlockFps;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FramerateLimitTracker.class)
public class FpsLimiterMixin {
    /**
     * Minecraft devuelve 60 en los menús, 10 minimizado y 30/10 si estás inactivo.
     * - "Desbloquear FPS": los menús van al máximo elegido en vez de 60.
     * - "FPS en segundo plano": minimizado, inactivo o en otra ventana se mantiene tu límite normal.
     */
    @Inject(method = "getFramerateLimit", at = @At("RETURN"), cancellable = true)
    private void nova$unlock(CallbackInfoReturnable<Integer> cir) {
        int v = cir.getReturnValueI();
        int max = Minecraft.getInstance().options.framerateLimit().get();
        if (v == 60 && UnlockFps.on()) {
            cir.setReturnValue(max);
        } else if (v < max && BackgroundFps.on()
                && (v == 10 || v == 30 || !Minecraft.getInstance().isWindowActive())) {
            // Minimizado, inactivo o con otra ventana delante (Alt+Tab): se queda tu límite normal.
            cir.setReturnValue(max);
        }
    }
}
