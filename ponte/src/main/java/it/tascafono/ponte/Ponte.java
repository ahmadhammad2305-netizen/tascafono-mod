package it.tascafono.ponte;

import static it.tascafono.rete.Protocollo.*;

import it.tascafono.rete.Protocollo;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Il centralino: sa chi e' collegato e inoltra dati che non puo' leggere. Non salva nulla. */
public final class Ponte {
    private static final int PER_IP = 6, AL_SECONDO = 150;
    private static final Pattern NOME = Pattern.compile("\"name\"\\s*:\\s*\"(\\w+)\"");

    private enum Stato { LIBERO, CHIAMA, SQUILLA, PARLA }

    private final boolean verifica;
    private final int massimo;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private final SecureRandom caso = new SecureRandom();
    /** Tutto lo stato condiviso si tocca solo con il lucchetto di "this". */
    private final Map<String, Sessione> sessioni = new HashMap<>();
    private final Map<String, Integer> perIp = new HashMap<>();
    private final Set<Runnable> aperte = new HashSet<>();
    private int collegati;

    public Ponte(boolean verifica, int massimo) {
        this.verifica = verifica;
        this.massimo = massimo;
    }

    private static String min(String n) {
        return n.toLowerCase(Locale.ROOT);
    }

    private static final class Sessione {
        final String nome;
        final byte[] chiave;
        final Runnable chiudi;
        final BlockingQueue<byte[]> uscita = new ArrayBlockingQueue<>(256);
        Set<String> rubrica = Set.of();
        final Set<String> visti = new HashSet<>();
        Stato stato = Stato.LIBERO;
        Sessione altro;

        Sessione(String nome, byte[] chiave, Runnable chiudi) {
            this.nome = nome;
            this.chiave = chiave;
            this.chiudi = chiudi;
        }

        void manda(byte[] b) {
            if (!uscita.offer(b)) chiudi.run();
        }
    }

    /** Gestisce un telefono; ritorna quando si scollega. La firma iniziale non e' ancora stata letta. */
    public void servi(InputStream ingresso, OutputStream out, String ip, Runnable chiudi) {
        synchronized (this) {
            if (collegati >= massimo || perIp.getOrDefault(ip, 0) >= PER_IP) {
                chiudi.run();
                return;
            }
            collegati++;
            perIp.merge(ip, 1, Integer::sum);
            aperte.add(chiudi);
        }
        Sessione s = null;
        Thread penna = null;
        try {
            DataInputStream in = new DataInputStream(new BufferedInputStream(ingresso));
            byte[] firma = new byte[FIRMA.length];
            in.readFully(firma);
            if (!Arrays.equals(firma, FIRMA)) return;
            byte[] r = new byte[16];
            caso.nextBytes(r);
            String sfida = HexFormat.of().formatHex(r);
            out.write(pacchetto(CIAO, x -> {
                x.writeUTF(sfida);
                x.writeBoolean(verifica);
            }));
            out.flush();

            DataInputStream p = apri(leggi(in));
            if (p.readByte() != ENTRA) return;
            String nome = p.readUTF();
            byte[] chiave = blocco(p, 128);
            String errore = null;
            if (!Protocollo.nomeValido(nome)) errore = "Nome non valido";
            else if (verifica) {
                nome = verificato(nome, Protocollo.prova(sfida, chiave));
                if (nome == null) errore = "Account Minecraft non verificato";
            }
            if (errore != null) {
                String e = errore;
                out.write(pacchetto(ERRORE, x -> x.writeUTF(e)));
                out.flush();
                return;
            }
            Sessione mia = s = new Sessione(nome, chiave, chiudi);
            Sessione vecchia;
            synchronized (this) {
                vecchia = sessioni.get(min(nome));
                if (vecchia != null) esce(vecchia);
                sessioni.put(min(nome), s);
                s.manda(pacchetto(DENTRO, null));
            }
            if (vecchia != null) vecchia.chiudi.run();
            penna = Thread.ofVirtual().start(() -> {
                try {
                    while (true) {
                        out.write(mia.uscita.take());
                        out.flush();
                    }
                } catch (IOException | InterruptedException e) {
                    chiudi.run();
                }
            });
            long secondo = 0;
            int quanti = 0;
            while (true) {
                byte[] b = leggi(in);
                long ora = System.nanoTime() / 1_000_000_000L;
                if (ora != secondo) {
                    secondo = ora;
                    quanti = 0;
                }
                if (++quanti > AL_SECONDO) return;
                synchronized (this) {
                    if (sessioni.get(min(nome)) != s) return;
                    gestisci(s, b);
                }
            }
        } catch (IOException e) {
            // telefono scollegato
        } finally {
            synchronized (this) {
                if (s != null && sessioni.get(min(s.nome)) == s) esce(s);
                collegati--;
                perIp.computeIfPresent(ip, (k, n) -> n > 1 ? n - 1 : null);
                aperte.remove(chiudi);
            }
            if (penna != null) penna.interrupt();
            chiudi.run();
        }
    }

    private static DataInputStream apri(byte[] b) {
        return new DataInputStream(new ByteArrayInputStream(b));
    }

    /** Il nome ufficiale se Mojang conferma, altrimenti null. */
    private String verificato(String nome, String impronta) {
        try {
            HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(
                    "https://sessionserver.mojang.com/session/minecraft/hasJoined?username=" + nome + "&serverId=" + impronta))
                    .timeout(Duration.ofSeconds(8)).build(), HttpResponse.BodyHandlers.ofString());
            Matcher m = NOME.matcher(r.body());
            return r.statusCode() == 200 && m.find() && m.group(1).equalsIgnoreCase(nome) ? m.group(1) : null;
        } catch (IOException e) {
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    private void esce(Sessione s) {
        sessioni.remove(min(s.nome));
        libera(s, "La linea è caduta");
        for (Sessione q : sessioni.values()) aggiorna(q, s.nome);
    }

    /** Ci si vede solo se ognuno ha l'altro in rubrica. */
    private boolean amici(Sessione a, Sessione b) {
        return a != b && a.rubrica.contains(min(b.nome)) && b.rubrica.contains(min(a.nome));
    }

    private void aggiorna(Sessione s, String chi) {
        Sessione q = sessioni.get(min(chi));
        boolean ora = q != null && amici(s, q);
        boolean prima = s.visti.contains(min(chi));
        if (!ora && !prima) return;
        if (ora) s.visti.add(min(chi));
        else s.visti.remove(min(chi));
        s.manda(pacchetto(PRESENZA, x -> {
            x.writeUTF(q == null ? chi : q.nome);
            x.writeBoolean(ora);
            blocco(x, ora ? q.chiave : new byte[0]);
        }));
    }

    private void libera(Sessione s, String motivo) {
        Sessione q = s.altro;
        s.altro = null;
        s.stato = Stato.LIBERO;
        if (q != null) {
            q.altro = null;
            q.stato = Stato.LIBERO;
            finita(q, motivo);
        }
    }

    private static void finita(Sessione s, String motivo) {
        s.manda(pacchetto(FINITA, x -> x.writeUTF(motivo)));
    }

    private void gestisci(Sessione s, byte[] b) throws IOException {
        DataInputStream p = apri(b);
        switch (p.readByte()) {
            case BATTITO -> s.manda(pacchetto(BATTITO, null));
            case RUBRICA -> {
                Set<String> nuova = new HashSet<>();
                for (int n = p.readUnsignedByte(); n > 0; n--) {
                    String x = p.readUTF();
                    if (Protocollo.nomeValido(x) && nuova.size() < 100) nuova.add(min(x));
                }
                Set<String> tutti = new HashSet<>(s.rubrica);
                tutti.addAll(nuova);
                s.rubrica = nuova;
                for (String n : tutti) {
                    Sessione q = sessioni.get(n);
                    if (q == null || q == s) continue;
                    // la chiave puo' essere cambiata: si rimanda sempre
                    s.visti.remove(n);
                    q.visti.remove(min(s.nome));
                    if (amici(s, q)) {
                        aggiorna(s, q.nome);
                        aggiorna(q, s.nome);
                    } else {
                        for (Sessione[] c : new Sessione[][]{{s, q}, {q, s}}) {
                            c[0].visti.add(min(c[1].nome));
                            aggiorna(c[0], c[1].nome);
                        }
                        if (s.altro == q) {
                            libera(s, "Chiamata terminata");
                            finita(s, "Chiamata terminata");
                        }
                    }
                }
            }
            case CHIAMA -> {
                Sessione q = sessioni.get(min(p.readUTF()));
                if (s.stato != Stato.LIBERO) return;
                if (q == null || !amici(s, q)) finita(s, "Non raggiungibile");
                else if (q.stato != Stato.LIBERO) finita(s, "Occupato");
                else {
                    s.stato = Stato.CHIAMA;
                    q.stato = Stato.SQUILLA;
                    s.altro = q;
                    q.altro = s;
                    q.manda(pacchetto(SQUILLA, x -> x.writeUTF(s.nome)));
                }
            }
            case RISPONDI -> {
                if (s.stato != Stato.SQUILLA) return;
                Sessione q = s.altro;
                s.stato = q.stato = Stato.PARLA;
                s.manda(pacchetto(IN_CORSO, x -> x.writeUTF(q.nome)));
                q.manda(pacchetto(IN_CORSO, x -> x.writeUTF(s.nome)));
            }
            case CHIUDI -> {
                if (s.altro == null) return;
                libera(s, s.stato == Stato.SQUILLA ? "Chiamata rifiutata" : s.stato == Stato.CHIAMA ? "Chiamata persa" : "Chiamata terminata");
                finita(s, "Chiamata terminata");
            }
            case TESTO -> {
                Sessione q = sessioni.get(min(p.readUTF()));
                byte[] t = blocco(p, 2048);
                if (q != null && amici(s, q)) {
                    q.manda(pacchetto(TESTO, x -> {
                        x.writeUTF(s.nome);
                        blocco(x, t);
                    }));
                }
            }
            case VOCE -> {
                if (s.stato != Stato.PARLA || b.length > 1200) return;
                byte[] v = p.readAllBytes();
                s.altro.uscita.offer(pacchetto(VOCE, x -> x.write(v)));
            }
            default -> {
            }
        }
    }

    public void ferma() {
        Runnable[] tutte;
        synchronized (this) {
            tutte = aperte.toArray(new Runnable[0]);
        }
        for (Runnable r : tutte) r.run();
        http.close();
    }
}
