package it.tascafono;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import it.tascafono.rete.Linea;
import it.tascafono.rete.Protocollo;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.multiplayer.resolver.ServerNameResolver;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Rubrica, messaggi e chiamate. Lo stato si tocca solo dal thread del gioco. */
public final class Telefonia {
    public enum Chiamata { NESSUNA, IN_USCITA, IN_ARRIVO, IN_CORSO }

    public static final class Messaggio {
        public boolean mio;
        public String testo, ora;
    }

    private static final class Dati {
        String ponte = "";
        List<String> rubrica = new ArrayList<>();
        Map<String, List<Messaggio>> messaggi = new HashMap<>();
    }

    private static final Logger LOG = LoggerFactory.getLogger("TascaFono");
    private static Dati dati;

    private static volatile int giro;
    private static Linea linea;
    public static boolean collegato;
    static String problema = "";
    private static final Set<String> online = new HashSet<>();
    static final Set<String> daLeggere = new HashSet<>();

    public static Chiamata chiamata = Chiamata.NESSUNA;
    static String conChi = "";
    private static long daQuando;
    private static Audio audio;
    static String avviso = "";
    static long avvisoFino;
    /** Frammenti di voce arrivati nella chiamata: serve ai test. */
    public static volatile int vociArrivate;

    private Telefonia() {
    }

    // ------------------------------------------------------------ dati

    private static Path file() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("tascafono").resolve("telefonia.json");
    }

    private static Dati dati() {
        if (dati == null) {
            try {
                if (Files.exists(file())) dati = new Gson().fromJson(Files.readString(file()), Dati.class);
            } catch (IOException | JsonParseException e) {
                LOG.warn("Rubrica illeggibile, ne comincio una nuova", e);
            }
            if (dati == null) dati = new Dati();
            if (dati.ponte == null) dati.ponte = "";
            if (dati.rubrica == null) dati.rubrica = new ArrayList<>();
            if (dati.messaggi == null) dati.messaggi = new HashMap<>();
        }
        return dati;
    }

    private static void salva() {
        try {
            Files.createDirectories(file().getParent());
            Path tmp = file().resolveSibling("telefonia.json.tmp");
            Files.writeString(tmp, new Gson().toJson(dati()));
            Files.move(tmp, file(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LOG.error("Rubrica non salvata", e);
        }
    }

    private static String min(String n) {
        return n.toLowerCase(Locale.ROOT);
    }

    public static List<String> rubrica() {
        return dati().rubrica;
    }

    public static String ponte() {
        return dati().ponte;
    }

    public static boolean online(String n) {
        return collegato && online.contains(min(n));
    }

    public static List<Messaggio> messaggi(String n) {
        return dati().messaggi.getOrDefault(min(n), List.of());
    }

    /** null se va bene, altrimenti cosa non va */
    public static String aggiungi(String n) {
        n = n.strip();
        if (!Protocollo.nomeValido(n)) return "Nome non valido";
        if (min(n).equals(min(Minecraft.getInstance().getUser().getName()))) return "Quello sei tu!";
        for (String x : rubrica()) if (min(x).equals(min(n))) return "C'è già";
        if (rubrica().size() >= 100) return "Rubrica piena";
        rubrica().add(n);
        salva();
        if (linea != null) linea.rubrica(rubrica());
        return null;
    }

    public static void rimuovi(String n) {
        rubrica().removeIf(x -> min(x).equals(min(n)));
        dati().messaggi.remove(min(n));
        online.remove(min(n));
        daLeggere.remove(min(n));
        salva();
        if (linea != null) linea.rubrica(rubrica());
    }

    private static void archivia(String n, boolean mio, String testo) {
        List<Messaggio> l = dati().messaggi.computeIfAbsent(min(n), k -> new ArrayList<>());
        Messaggio m = new Messaggio();
        m.mio = mio;
        m.testo = testo;
        m.ora = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
        l.add(m);
        while (l.size() > 200) l.removeFirst();
        salva();
    }

    public static boolean scrivi(String n, String testo) {
        testo = testo.strip();
        if (testo.isEmpty() || linea == null || !online(n) || !linea.testo(n, testo)) return false;
        archivia(n, true, testo);
        return true;
    }

    // ------------------------------------------------------------ linea

    public static void imposta(String indirizzo) {
        dati().ponte = indirizzo.strip();
        salva();
        scollega();
        avvia();
    }

    private static void scollega() {
        giro++;
        if (linea != null) linea.close();
        linea = null;
        caduta("");
    }

    private static void caduta(String motivo) {
        collegato = false;
        problema = motivo;
        online.clear();
        if (chiamata != Chiamata.NESSUNA) fine("La linea è caduta");
    }

    private static boolean avviata;

    /** Chiamato quando si entra in un mondo; la linea resta su anche cambiando server. */
    static void entraNelMondo() {
        if (!avviata) avvia();
    }

    private static void avvia() {
        avviata = true;
        String dove = dati().ponte;
        if (dove.isEmpty()) return;
        int mio = ++giro;
        Thread.ofPlatform().daemon().name("TascaFono linea").start(() -> {
            int attesa = 3;
            while (giro == mio) {
                String motivo;
                try {
                    var utente = Minecraft.getInstance().getUser();
                    InetSocketAddress a = ServerNameResolver.DEFAULT.resolveAddress(ServerAddress.parseString(dove))
                            .orElseThrow(() -> new IOException("Indirizzo sconosciuto")).asInetSocketAddress();
                    Linea l = new Linea(utente.getName(), new Orecchio(mio));
                    List<String> r = Minecraft.getInstance().submit(() -> {
                        if (giro == mio) linea = l;
                        return List.copyOf(rubrica());
                    }).join();
                    long inizio = System.currentTimeMillis();
                    try {
                        l.collega(a, impronta -> Minecraft.getInstance().services().sessionService()
                                .joinServer(utente.getProfileId(), utente.getAccessToken(), impronta), r);
                    } finally {
                        if (System.currentTimeMillis() - inizio > 60000) attesa = 3;
                    }
                    motivo = "Linea persa";
                } catch (java.net.SocketException | java.net.SocketTimeoutException | java.io.EOFException e) {
                    motivo = "Il ponte non risponde";
                } catch (com.mojang.authlib.exceptions.AuthenticationException e) {
                    motivo = "Account non verificato";
                } catch (Exception e) {
                    motivo = e.getMessage() == null ? e.toString() : e.getMessage();
                }
                String m = motivo;
                Minecraft.getInstance().execute(() -> {
                    if (giro == mio) {
                        linea = null;
                        caduta(m);
                    }
                });
                try {
                    Thread.sleep(attesa * 1000L);
                } catch (InterruptedException e) {
                    return;
                }
                attesa = Math.min(60, attesa * 2);
            }
        });
    }

    private record Orecchio(int mio) implements Linea.Ascolto {
        private void gioco(Runnable r) {
            Minecraft.getInstance().execute(() -> {
                if (giro == mio) r.run();
            });
        }

        @Override
        public void collegata() {
            gioco(() -> {
                collegato = true;
                problema = "";
            });
        }

        @Override
        public void presenza(String nome, boolean si) {
            gioco(() -> {
                if (si) online.add(min(nome));
                else online.remove(min(nome));
            });
        }

        @Override
        public void squilla(String nome) {
            gioco(() -> {
                chiamata = Chiamata.IN_ARRIVO;
                conChi = nome;
                daQuando = System.currentTimeMillis();
            });
        }

        @Override
        public void inCorso(String nome) {
            gioco(() -> {
                chiamata = Chiamata.IN_CORSO;
                conChi = nome;
                daQuando = System.currentTimeMillis();
                vociArrivate = 0;
                if (audio != null) audio.close();
                Linea l = linea;
                audio = new Audio(l::voce);
            });
        }

        @Override
        public void finita(String motivo) {
            gioco(() -> fine(motivo));
        }

        @Override
        public void testo(String da, String testo) {
            String t = testo.length() > 400 ? testo.substring(0, 400) : testo;
            gioco(() -> {
                archivia(da, false, t);
                boolean davanti = Minecraft.getInstance().screen instanceof SchermoTelefono s && s.staLeggendo(da);
                if (!davanti) {
                    daLeggere.add(min(da));
                    avvisa("✉ " + da + ": " + t);
                }
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.5f, .5f));
            });
        }

        @Override
        public void voce(byte[] suono) {
            vociArrivate++;
            Audio a = audio;
            if (a != null) a.riproduci(suono);
        }
    }

    private static void avvisa(String s) {
        avviso = s;
        avvisoFino = System.currentTimeMillis() + 5000;
    }

    // ------------------------------------------------------------ chiamate

    public static void chiama(String n) {
        if (chiamata != Chiamata.NESSUNA || linea == null || !online(n)) return;
        chiamata = Chiamata.IN_USCITA;
        conChi = n;
        daQuando = System.currentTimeMillis();
        linea.chiama(n);
    }

    public static void rispondi() {
        if (chiamata == Chiamata.IN_ARRIVO && linea != null) linea.rispondi();
    }

    public static void riaggancia() {
        if (chiamata == Chiamata.NESSUNA) return;
        if (linea != null) linea.chiudiChiamata();
        fine("Chiamata terminata");
    }

    private static void fine(String motivo) {
        if (audio != null) audio.close();
        audio = null;
        if (chiamata == Chiamata.NESSUNA) return;
        chiamata = Chiamata.NESSUNA;
        avvisa(conChi + " · " + motivo);
    }

    static String durata() {
        long s = (System.currentTimeMillis() - daQuando) / 1000;
        return String.format("%d:%02d", s / 60, s % 60);
    }

    static boolean muto() {
        return audio != null && audio.muto;
    }

    static void cambiaMuto() {
        if (audio != null) audio.muto = !audio.muto;
    }

    static float livello() {
        return audio == null ? 0 : audio.livello;
    }

    static boolean senzaMicrofono() {
        return audio != null && Boolean.FALSE.equals(audio.microfono);
    }

    /** Dal test: manda un frammento come se venisse dal microfono. */
    public static void voceDiProva(byte[] b) {
        if (linea != null) linea.voce(b);
    }

    static void tic(Minecraft mc) {
        if (chiamata != Chiamata.IN_ARRIVO && chiamata != Chiamata.IN_USCITA) return;
        long ms = System.currentTimeMillis() - daQuando;
        if (chiamata == Chiamata.IN_USCITA && ms > 30000) {
            riaggancia();
            avvisa(conChi + " · Nessuna risposta");
            return;
        }
        long passo = ms / 50 % 40;
        if (passo == 0 || passo == 4 && chiamata == Chiamata.IN_ARRIVO) {
            if (System.currentTimeMillis() - ultimoSquillo < 120) return;
            ultimoSquillo = System.currentTimeMillis();
            boolean arrivo = chiamata == Chiamata.IN_ARRIVO;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), arrivo ? passo == 0 ? 1.2f : 1.6f : .7f, arrivo ? .7f : .3f));
        }
    }

    private static long ultimoSquillo;
}
