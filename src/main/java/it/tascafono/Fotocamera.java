package it.tascafono;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/** Stato della fotocamera. La foto e' il fotogramma vero del gioco, senza HUD ne' mani. */
public final class Fotocamera {
    static final int LARGHEZZA = 480, ALTEZZA = 640;
    /** Quota dell'altezza dello schermo occupata dal mirino: la foto e' esattamente quell'area. */
    static final double QUOTA = 0.80;

    public static boolean attiva;
    public static boolean selfie;
    static long lampo;

    private static CameraType visualePrima;
    private static boolean hudPrima;
    private static int fotogrammi;
    private static long ultima;

    private Fotocamera() {
    }

    public static void apri(boolean davanti) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(null);
        if (!attiva) visualePrima = mc.options.getCameraType();
        attiva = true;
        imposta(davanti);
    }

    public static void gira() {
        if (attiva && fotogrammi == 0) imposta(!selfie);
    }

    private static void imposta(boolean davanti) {
        selfie = davanti;
        Minecraft.getInstance().options.setCameraType(davanti ? CameraType.THIRD_PERSON_FRONT : CameraType.FIRST_PERSON);
    }

    public static void chiudi() {
        if (!attiva) return;
        Minecraft mc = Minecraft.getInstance();
        if (fotogrammi > 0) mc.options.hideGui = hudPrima;
        fotogrammi = 0;
        attiva = false;
        selfie = false;
        mc.options.setCameraType(visualePrima);
    }

    public static void scatta() {
        long ora = System.currentTimeMillis();
        if (!attiva || fotogrammi > 0 || ora - ultima < 600) return;
        ultima = ora;
        Minecraft mc = Minecraft.getInstance();
        hudPrima = mc.options.hideGui;
        mc.options.hideGui = true;
        fotogrammi = 2;
    }

    /** Chiamato alla fine di ogni fotogramma. */
    public static void fineFotogramma() {
        if (fotogrammi == 0 || --fotogrammi > 0) return;
        Minecraft mc = Minecraft.getInstance();
        Screenshot.takeScreenshot(mc.getMainRenderTarget(), Fotocamera::ritaglia);
        mc.options.hideGui = hudPrima;
        lampo = System.currentTimeMillis();
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.SPYGLASS_USE, 1.7f));
    }

    private static void ritaglia(NativeImage intera) {
        try (intera) {
            int h = (int) (intera.getHeight() * QUOTA);
            int w = Math.min(intera.getWidth(), h * LARGHEZZA / ALTEZZA);
            NativeImage foto = new NativeImage(LARGHEZZA, ALTEZZA, false);
            intera.resizeSubRectTo((intera.getWidth() - w) / 2, (intera.getHeight() - h) / 2, w, h, foto);
            Album.salva(foto);
        }
    }
}
