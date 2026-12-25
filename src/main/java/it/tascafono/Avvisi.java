package it.tascafono;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** Etichetta in alto: chiamata in arrivo o in corso, messaggi nuovi. */
final class Avvisi {
    private Avvisi() {
    }

    static void disegna(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.screen instanceof SchermoTelefono) return;
        Font f = mc.font;
        String tasto = TascaFonoClient.tasto.getTranslatedKeyMessage().getString();
        String s;
        int c;
        switch (Telefonia.chiamata) {
            case IN_ARRIVO -> {
                s = Telefonia.conChi + " ti chiama · premi " + tasto;
                c = Tinte.CORALLO;
            }
            case IN_USCITA -> {
                s = "Chiamo " + Telefonia.conChi + "…";
                c = Tinte.MIELE;
            }
            case IN_CORSO -> {
                s = Telefonia.conChi + " · " + Telefonia.durata() + (Telefonia.muto() ? " · muto" : "");
                c = Tinte.ACQUA;
            }
            default -> {
                if (System.currentTimeMillis() > Telefonia.avvisoFino) return;
                s = Telefonia.avviso.length() > 48 ? Telefonia.avviso.substring(0, 47) + "…" : Telefonia.avviso;
                c = Tinte.MIELE;
            }
        }
        int w = f.width(s) + 22, x = (g.guiWidth() - w) / 2;
        Tinte.tondo(g, x, 6, w, 18, 6, 0xF010222B);
        Tinte.tondo(g, x + 6, 12, 6, 6, 3, c);
        g.drawString(f, s, x + 16, 11, Tinte.CARTA, false);
    }
}
