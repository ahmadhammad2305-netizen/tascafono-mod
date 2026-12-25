package it.tascafono.test;

import it.tascafono.Album;
import it.tascafono.Audio;
import it.tascafono.Appunti;
import it.tascafono.Fotocamera;
import it.tascafono.SchermoTelefono;
import it.tascafono.TascaFonoClient;
import it.tascafono.Telefonia;
import it.tascafono.rete.Linea;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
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
        try (TestSingleplayerContext mondo = c.worldBuilder().setUseConsistentSettings(!"normale".equals(System.getenv("MONDO"))).create()) {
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
            chiamate(c);
        }
    }

    /** Un secondo telefono, "Nina", collegato allo stesso ponte: un vero server Paper separato da questo mondo. */
    private static void chiamate(ClientGameTestContext c) {
        for (int v = -32000; v <= 32000; v += 97) {
            int errore = Math.abs(Audio.espandi(Audio.comprimi((short) v)) - v);
            verifica(errore <= Math.max(8, Math.abs(v) / 16), "voce distorta: " + v);
        }
        String io = c.computeOnClient(mc -> mc.getUser().getName());
        AtomicReference<String> testo = new AtomicReference<>(), stato = new AtomicReference<>("");
        AtomicInteger voci = new AtomicInteger();
        Linea nina;
        try {
            nina = new Linea("Nina", new Linea.Ascolto() {
                public void collegata() { }
                public void presenza(String n, boolean si) { stato.set(si ? "vede" : "nonvede"); }
                public void squilla(String n) { stato.set("squilla"); }
                public void inCorso(String n) { stato.set("incorso"); }
                public void finita(String m) { stato.set("finita"); }
                public void testo(String da, String t) { testo.set(t); }
                public void voce(byte[] b) { voci.incrementAndGet(); }
            });
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        Thread.ofVirtual().start(() -> {
            try {
                nina.collega(new InetSocketAddress("127.0.0.1", 25565), x -> { }, List.of(io));
            } catch (Exception e) {
                System.out.println("Nina scollegata: " + e);
            }
        });
        c.runOnClient(mc -> Telefonia.imposta("127.0.0.1:25565"));
        c.waitFor(mc -> Telefonia.collegato, 400);
        c.runOnClient(mc -> mc.setScreen(new SchermoTelefono()));
        c.runOnClient(mc -> ((SchermoTelefono) mc.screen).vai(SchermoTelefono.Pagina.PONTE));
        c.waitTicks(3);
        c.takeScreenshot("a-ponte");
        c.runOnClient(mc -> ((SchermoTelefono) mc.screen).vai(SchermoTelefono.Pagina.AGGIUNGI));
        c.waitTicks(2);
        c.getInput().typeChars("Nina");
        c.getInput().pressKey(257);
        c.waitFor(mc -> Telefonia.online("Nina"));
        c.runOnClient(mc -> Telefonia.aggiungi("Teo_99"));
        c.waitTicks(3);
        c.takeScreenshot("b-rubrica");

        nina.testo(io, "Ciao! Sono su un altro server, mi senti?");
        c.waitFor(mc -> Telefonia.messaggi("Nina").size() == 1);
        c.runOnClient(mc -> ((SchermoTelefono) mc.screen).apriChat("Nina"));
        c.waitTicks(2);
        c.getInput().typeChars("Forte e chiaro");
        c.getInput().pressKey(257);
        c.waitFor(mc -> "Forte e chiaro".equals(testo.get()));
        c.waitTicks(3);
        c.takeScreenshot("c-chat");

        c.runOnClient(mc -> mc.setScreen(null));
        nina.chiama(io);
        c.waitFor(mc -> Telefonia.chiamata == Telefonia.Chiamata.IN_ARRIVO);
        c.waitTicks(3);
        c.takeScreenshot("d-squilla");
        c.getInput().pressKey(TascaFonoClient.tasto);
        c.waitForScreen(SchermoTelefono.class);
        c.waitTicks(3);
        c.takeScreenshot("e-in-arrivo");
        clic(c, 27, 55); // Rispondi
        c.waitFor(mc -> Telefonia.chiamata == Telefonia.Chiamata.IN_CORSO && stato.get().equals("incorso"));
        for (int i = 0; i < 25; i++) {
            nina.voce(new byte[Audio.PEZZO]);
            c.runOnClient(mc -> Telefonia.voceDiProva(new byte[Audio.PEZZO]));
            c.waitTick();
        }
        c.waitFor(mc -> Telefonia.vociArrivate >= 20 && voci.get() >= 20);
        c.takeScreenshot("f-in-corso");
        c.runOnClient(mc -> Telefonia.riaggancia());
        c.waitFor(mc -> stato.get().equals("finita"));

        // chi toglie l'altro dalla rubrica sparisce
        c.runOnClient(mc -> Telefonia.rimuovi("Nina"));
        c.waitFor(mc -> stato.get().equals("nonvede"));
        nina.close();
        System.out.println("PROVA CHIAMATE RIUSCITA");
    }
}
