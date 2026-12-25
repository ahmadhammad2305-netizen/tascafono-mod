package it.tascafono;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** Colori e forme di base del telefono. */
final class Tinte {
    static final int SABBIA = 0xFFE9DCC3, SABBIA_SCURA = 0xFFC9B894, CORALLO = 0xFFE8654A, CORALLO_SCURO = 0xFFB8452E;
    static final int NOTTE = 0xFF10222B, PETROLIO = 0xFF1F4E5A, ACQUA = 0xFF6FC3B8, MIELE = 0xFFF0B84C, CARTA = 0xFFF7F0E1;
    static final int GRIGIO = 0xFF8FA6AA;

    private Tinte() {
    }

    static void tondo(GuiGraphics g, int x, int y, int w, int h, int r, int c) {
        for (int i = 0; i < r; i++) {
            double d = r - i - .5;
            int rientro = (int) Math.round(r - Math.sqrt(r * r - d * d));
            g.fill(x + rientro, y + i, x + w - rientro, y + i + 1, c);
            g.fill(x + rientro, y + h - i - 1, x + w - rientro, y + h - i, c);
        }
        g.fill(x, y + r, x + w, y + h - r, c);
    }

    static void testo(GuiGraphics g, Font f, String s, int x, int y, float scala, int c) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scala, scala);
        g.drawString(f, s, 0, 0, c, false);
        g.pose().popMatrix();
    }

    static void centrato(GuiGraphics g, Font f, String s, int cx, int y, float scala, int c) {
        testo(g, f, s, Math.round(cx - f.width(s) * scala / 2), y, scala, c);
    }
}
