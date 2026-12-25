package it.tascafono.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import it.tascafono.Fotocamera;
import it.tascafono.SchermoTelefono;
import it.tascafono.TascaFonoClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
abstract class ItemInHandRendererMixin {
    /** Il telefono sta nella mano secondaria: la principale resta libera. */
    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), argsOnly = true)
    private ItemStack tascafono$inMano(ItemStack vero, AbstractClientPlayer p, float a, float b, InteractionHand mano) {
        boolean aperto = Minecraft.getInstance().screen instanceof SchermoTelefono;
        return mano == InteractionHand.OFF_HAND && TascaFonoClient.inMano && !aperto ? TascaFonoClient.modello() : vero;
    }

    @Inject(method = "renderHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void tascafono$nascondi(float t, PoseStack s, SubmitNodeCollector c, LocalPlayer p, int luce, CallbackInfo ci) {
        if (Fotocamera.attiva) ci.cancel();
    }
}
