package it.tascafono.mixin;

import it.tascafono.Fotocamera;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Nei selfie l'obiettivo sta a un braccio di distanza, non a quattro blocchi. */
@Mixin(Camera.class)
abstract class CameraMixin {
    @ModifyVariable(method = "getMaxZoom", at = @At("HEAD"), argsOnly = true)
    private float tascafono$braccio(float distanza) {
        return Fotocamera.attiva && Fotocamera.selfie ? Math.min(distanza, 1.7f) : distanza;
    }
}
