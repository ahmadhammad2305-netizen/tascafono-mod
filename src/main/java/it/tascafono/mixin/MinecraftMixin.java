package it.tascafono.mixin;

import it.tascafono.Fotocamera;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @org.spongepowered.asm.mixin.Shadow private int rightClickDelay;

    /** Con la fotocamera aperta il tasto destro gira l'obiettivo e non tocca il mondo. */
    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void tascafono$gira(CallbackInfo ci) {
        if (!Fotocamera.attiva) return;
        rightClickDelay = 10;
        Fotocamera.gira();
        ci.cancel();
    }
}
