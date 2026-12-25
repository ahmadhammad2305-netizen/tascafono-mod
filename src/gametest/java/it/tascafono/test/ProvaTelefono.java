package it.tascafono.test;

import it.tascafono.Album;
import it.tascafono.Appunti;
import it.tascafono.Fotocamera;
import it.tascafono.SchermoTelefono;
import it.tascafono.TascaFonoClient;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** Avvia Minecraft, crea un mondo e usa il telefono con mouse e tastiera veri. */
public final class ProvaTelefono implements FabricClientGameTest {
    private static void verifica(boolean ok, String cosa) {
        if (!ok) throw new AssertionError(cosa);
    }

    private static void clic(ClientGameTestContext c, int dx, int dy) {
        double[] p = c.computeOnClient(mc -> {
            double s = mc.getWindow().getGuiScale();
            return new double[]{(mc.getWindow().getGuiScaledWidth() / 2 + dx) * s, (mc.getWindow().getGuiScaledHeight() / 2 + dy) * s};
        });
        c.getInput().setCursorPos(p[0], p[1]);
        c.waitTick();
        c.getInput().pressMouse(0);
        c.waitTicks(3);
    }

    @Override
    public void runTest(ClientGameTestContext c) {
        try (TestSingleplayerContext mondo = c.worldBuilder().create()) {
            mondo.getClientWorld().waitForChunksRender();
            mondo.getServer().runCommand("fill ~-3 ~-1 ~6 ~3 ~3 ~8 minecraft:oak_planks");
            mondo.getServer().runCommand("setblock ~2 ~ ~4 minecraft:poppy");
            mondo.getServer().runCommand("summon minecraft:cow ~-1 ~ ~4 {NoAI:1b,Rotation:[150f,0f]}");
            mondo.getServer().runCommand("time set 2000");
            mondo.getServer().runCommand("tp @a ~ ~ ~ 0 5");
            c.waitTicks(20);

            c.getInput().pressKey(TascaFonoClient.tasto);
            c.waitForScreen(SchermoTelefono.class);
            c.waitTicks(3);
            c.takeScreenshot("1-home");

            clic(c, 0, -30); // riquadro Fotocamera
            verifica(c.computeOnClient(mc -> Fotocamera.attiva && !Fotocamera.selfie), "la fotocamera non si apre");
            c.takeScreenshot("2-mirino");
            c.getInput().pressMouse(0);
            c.waitFor(mc -> Album.foto().size() == 1);
            verifica(!c.computeOnClient(mc -> mc.options.hideGui), "HUD rimasto nascosto");

            c.waitTicks(15);
            c.getInput().pressMouse(1);
            c.waitTicks(3);
            verifica(c.computeOnClient(mc -> Fotocamera.selfie), "il selfie non si apre");
            c.takeScreenshot("3-selfie");
            c.getInput().pressMouse(0);
            c.waitFor(mc -> Album.foto().size() == 2);

            c.waitTicks(5);
            c.getInput().pressKey(TascaFonoClient.tasto);
            c.waitForScreen(SchermoTelefono.class);
            verifica(c.computeOnClient(mc -> !Fotocamera.attiva && mc.options.getCameraType().isFirstPerson()), "visuale non ripristinata");
            c.runOnClient(mc -> ((SchermoTelefono) mc.screen).vai(SchermoTelefono.Pagina.GALLERIA));
            c.waitTicks(3);
            c.takeScreenshot("4-galleria");
            clic(c, -40, -55); // prima foto
            c.takeScreenshot("5-foto");

            c.runOnClient(mc -> ((SchermoTelefono) mc.screen).apriNota(-1));
            c.waitTicks(3);
            c.getInput().typeChars("Coordinate della miniera: 120 11 -340");
            c.waitTicks(3);
            c.takeScreenshot("6-nota");
            c.runOnClient(mc -> ((SchermoTelefono) mc.screen).vai(SchermoTelefono.Pagina.NOTE));
            c.waitTicks(3);
            c.takeScreenshot("7-note");
            verifica(c.computeOnClient(mc -> Appunti.tutte().size()) == 1, "nota non salvata");
            c.runOnClient(mc -> ((SchermoTelefono) mc.screen).vai(SchermoTelefono.Pagina.HOME));
            c.waitTicks(3);
            c.takeScreenshot("8-home-piena");

            c.runOnClient(mc -> mc.setScreen(null));
            c.waitTicks(10);
            c.takeScreenshot("9-in-mano");
        }
    }
}
