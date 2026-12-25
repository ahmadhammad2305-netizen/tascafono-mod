package it.tascafono;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** Quello che si vede mentre la fotocamera e' aperta. */
final class Mirino {
    private Mirino() {
    }

    static void disegna(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (!Fotocamera.attiva || mc.options.hideGui) return;
        Font f = mc.font;
        int W = g.guiWidth(), H = g.guiHeight();
        int h = (int) (H * Fotocamera.QUOTA), w = h * Fotocamera.LARGHEZZA / Fotocamera.ALTEZZA;
        int x = (W - w) / 2, y = (H - h) / 2, x2 = x + w, y2 = y + h;

        int buio = 0xB0081218;
        g.fill(0, 0, x - 6, H, buio);
        g.fill(x2 + 6, 0, W, H, buio);
        // guscio
        g.fill(x - 6, 0, x, H, Tinte.SABBIA);
        g.fill(x2, 0, x2 + 6, H, Tinte.SABBIA);
        g.fill(x - 7, 0, x - 6, H, Tinte.SABBIA_SCURA);
        g.fill(x2 + 6, 0, x2 + 7, H, Tinte.SABBIA_SCURA);
        g.fill(x2 + 6, H / 3, x2 + 9, H / 3 + 26, Tinte.CORALLO);
        g.fill(x, 0, x2, y, Tinte.NOTTE);
        g.fill(x, y2, x2, H, Tinte.NOTTE);

        // terzi e angoli
        int filo = 0x40FFFFFF;
        g.fill(x + w / 3, y, x + w / 3 + 1, y2, filo);
        g.fill(x + 2 * w / 3, y, x + 2 * w / 3 + 1, y2, filo);
        g.fill(x, y + h / 3, x2, y + h / 3 + 1, filo);
        g.fill(x, y + 2 * h / 3, x2, y + 2 * h / 3 + 1, filo);
        for (int i = 0; i < 4; i++) {
            int ax = (i & 1) == 0 ? x + 4 : x2 - 5, ay = i < 2 ? y + 4 : y2 - 5;
            int dx = (i & 1) == 0 ? 0 : -9, dy = i < 2 ? 0 : -9;
            g.fill(ax + dx, ay, ax + dx + 10, ay + 1, Tinte.MIELE);
            g.fill(ax, ay + dy, ax + 1, ay + dy + 10, Tinte.MIELE);
        }

        int cx = W / 2;
        Tinte.centrato(g, f, Fotocamera.selfie ? "Selfie" : "Fotocamera", cx, y / 2 - 4, 1f, Tinte.CARTA);
        int cy = y2 + (H - y2) / 2;
        Tinte.tondo(g, cx - 9, cy - 9, 18, 18, 6, Tinte.CARTA);
        Tinte.tondo(g, cx - 7, cy - 7, 14, 14, 5, Tinte.CORALLO);

        // comandi, a lato
        String[][] aiuto = {{"Sinistro", "scatta"}, {"Destro", "gira"},
                {TascaFonoClient.tasto.getTranslatedKeyMessage().getString(), "esci"}};
        for (int i = 0; i < aiuto.length; i++) {
            int ty = H / 2 - 24 + i * 18;
            g.drawString(f, aiuto[i][0], x2 + 16, ty, Tinte.MIELE);
            g.drawString(f, aiuto[i][1], x2 + 20 + f.width(aiuto[i][0]), ty, Tinte.CARTA);
        }

        long passato = System.currentTimeMillis() - Fotocamera.lampo;
        if (passato < 260) g.fill(x, y, x2, y2, (int) (230 * (1 - passato / 260.0)) << 24 | 0xFFFFFF);
        else if (passato < 1800) Tinte.centrato(g, f, "Salvata in galleria", cx, y2 - 16, 1f, Tinte.CARTA);
    }
}
