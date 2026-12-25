package it.tascafono;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

public final class TascaFonoClient implements ClientModInitializer {
    public static final String ID = "tascafono";

    public static KeyMapping tasto;
    /** true quando il telefono e' in mano, anche a schermo chiuso. */
    public static boolean inMano;

    private static ItemStack modello;

    public static Identifier id(String percorso) {
        return Identifier.fromNamespaceAndPath(ID, percorso);
    }

    /** Oggetto finto, solo per il disegno: non esiste nell'inventario e il server non lo vede. */
    public static ItemStack modello() {
        if (modello == null) {
            modello = new ItemStack(Items.PAPER);
            modello.set(DataComponents.ITEM_MODEL, id("telefono"));
        }
        return modello;
    }

    @Override
    public void onInitializeClient() {
        KeyMapping.Category categoria = KeyMapping.Category.register(id("principale"));
        tasto = KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.tascafono.apri", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, categoria));

        ClientTickEvents.END_CLIENT_TICK.register(TascaFonoClient::tic);
        ClientPreAttackCallback.EVENT.register((mc, p, clic) -> {
            if (!Fotocamera.attiva) return false;
            if (clic > 0) Fotocamera.scatta();
            return true;
        });

        HudElementRegistry.addLast(id("mirino"), (g, t) -> Mirino.disegna(g));
        HudElementRegistry.addLast(id("avvisi"), (g, t) -> Avvisi.disegna(g));
        for (Identifier e : new Identifier[]{VanillaHudElements.CROSSHAIR, VanillaHudElements.HOTBAR,
                VanillaHudElements.HEALTH_BAR, VanillaHudElements.ARMOR_BAR, VanillaHudElements.FOOD_BAR,
                VanillaHudElements.AIR_BAR, VanillaHudElements.INFO_BAR, VanillaHudElements.EXPERIENCE_LEVEL,
                VanillaHudElements.HELD_ITEM_TOOLTIP}) {
            HudElementRegistry.replaceElement(e, vecchio -> (g, t) -> {
                if (!Fotocamera.attiva) vecchio.render(g, t);
            });
        }
    }

    private static void tic(Minecraft mc) {
        Telefonia.tic(mc);
        if (mc.level == null || mc.player == null) {
            Fotocamera.chiudi();
            inMano = false;
            return;
        }
        Telefonia.entraNelMondo();
        if (Fotocamera.attiva && mc.screen != null) Fotocamera.chiudi();
        while (tasto.consumeClick()) {
            if (mc.screen != null) continue;
            Fotocamera.chiudi();
            inMano = true;
            mc.setScreen(new SchermoTelefono());
        }
    }
}
