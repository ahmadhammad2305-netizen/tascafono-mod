package it.tascafono.rete;

import static it.tascafono.rete.Protocollo.*;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/** Il telefono collegato al ponte. Non dipende da Minecraft. */
public final class Linea implements AutoCloseable {
    public interface Ascolto {
        void collegata();

        void presenza(String nome, boolean online);

        void squilla(String nome);

        void inCorso(String nome);

        void finita(String motivo);

        void testo(String da, String testo);

        void voce(byte[] suono);
    }

    /** Dimostra a Mojang che l'account e' nostro. */
    public interface Account {
        void prova(String impronta) throws Exception;
    }

    private final String nome;
    private final Ascolto ascolto;
    private final KeyPair chiave;
    private final Socket socket = new Socket();
    private final BlockingQueue<byte[]> uscita = new ArrayBlockingQueue<>(256);
    private final Map<String, Cifra> cifre = new ConcurrentHashMap<>();
    private volatile String conChi;
    private volatile boolean chiusa;

    public Linea(String nome, Ascolto ascolto) throws GeneralSecurityException {
        this.nome = nome;
        this.ascolto = ascolto;
        this.chiave = Cifra.nuovaChiave();
    }

    private static String min(String n) {
        return n.toLowerCase(Locale.ROOT);
    }

    /** Resta in ascolto finche' la linea non cade. */
    public void collega(InetSocketAddress dove, Account account, Collection<String> rubrica) throws Exception {
        try (socket) {
            socket.setTcpNoDelay(true);
            socket.connect(dove, 8000);
            socket.setSoTimeout(45000);
            OutputStream o = socket.getOutputStream();
            o.write(FIRMA);
            o.flush();
            DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            DataInputStream p = apri(leggi(in));
            if (p.readByte() != CIAO) throw new IOException("Il ponte non risponde");
            String sfida = p.readUTF();
            boolean verifica = p.readBoolean();
            byte[] pub = chiave.getPublic().getEncoded();
            if (verifica) account.prova(Protocollo.prova(sfida, pub));
            manda(pacchetto(ENTRA, x -> {
                x.writeUTF(nome);
                blocco(x, pub);
            }));
            rubrica(rubrica);
            Thread.ofVirtual().start(() -> scrivi(o));
            while (true) ricevi(apri(leggi(in)));
        } finally {
            chiusa = true;
        }
    }

    private static DataInputStream apri(byte[] b) {
        return new DataInputStream(new java.io.ByteArrayInputStream(b));
    }

    private void scrivi(OutputStream o) {
        try {
            while (!chiusa) {
                byte[] b = uscita.poll(15, TimeUnit.SECONDS);
                o.write(b == null ? pacchetto(BATTITO, null) : b);
                o.flush();
            }
        } catch (IOException | InterruptedException e) {
            close();
        }
    }

    private void ricevi(DataInputStream p) throws IOException {
        switch (p.readByte()) {
            case DENTRO -> ascolto.collegata();
            case ERRORE -> throw new IOException(p.readUTF());
            case PRESENZA -> {
                String n = p.readUTF();
                boolean online = p.readBoolean();
                byte[] pub = blocco(p, 128);
                cifre.remove(min(n));
                if (online) {
                    try {
                        cifre.put(min(n), new Cifra(chiave, pub));
                    } catch (GeneralSecurityException e) {
                        online = false;
                    }
                }
                ascolto.presenza(n, online);
            }
            case SQUILLA -> ascolto.squilla(p.readUTF());
            case IN_CORSO -> {
                conChi = p.readUTF();
                ascolto.inCorso(conChi);
            }
            case FINITA -> {
                conChi = null;
                ascolto.finita(p.readUTF());
            }
            case TESTO -> {
                String da = p.readUTF();
                byte[] t = decifra(TESTO, da, blocco(p, MAX));
                if (t != null) ascolto.testo(da, new String(t, StandardCharsets.UTF_8));
            }
            case VOCE -> {
                String da = conChi;
                byte[] v = da == null ? null : decifra(VOCE, da, p.readAllBytes());
                if (v != null) ascolto.voce(v);
            }
            default -> {
            }
        }
    }

    private byte[] decifra(byte tipo, String da, byte[] b) {
        Cifra c = cifre.get(min(da));
        if (c == null) return null;
        try {
            return c.apri(tipo, da, b);
        } catch (GeneralSecurityException e) {
            return null;
        }
    }

    private void manda(byte[] b) {
        if (!uscita.offer(b)) close();
    }

    public void rubrica(Collection<String> nomi) {
        List<String> l = nomi.stream().limit(100).toList();
        manda(pacchetto(RUBRICA, x -> {
            x.writeByte(l.size());
            for (String n : l) x.writeUTF(n);
        }));
    }

    public void chiama(String chi) {
        manda(pacchetto(CHIAMA, x -> x.writeUTF(chi)));
    }

    public void rispondi() {
        manda(pacchetto(RISPONDI, null));
    }

    public void chiudiChiamata() {
        manda(pacchetto(CHIUDI, null));
    }

    /** false se l'altro non e' raggiungibile */
    public boolean testo(String a, String t) {
        Cifra c = cifre.get(min(a));
        if (c == null || chiusa) return false;
        try {
            byte[] b = c.chiudi(TESTO, nome, t.getBytes(StandardCharsets.UTF_8));
            manda(pacchetto(TESTO, x -> {
                x.writeUTF(a);
                blocco(x, b);
            }));
            return true;
        } catch (GeneralSecurityException e) {
            return false;
        }
    }

    public void voce(byte[] suono) {
        String a = conChi;
        Cifra c = a == null ? null : cifre.get(min(a));
        if (c == null) return;
        try {
            byte[] b = c.chiudi(VOCE, nome, suono);
            uscita.offer(pacchetto(VOCE, x -> x.write(b))); // se la rete e' lenta si perde un pezzetto
        } catch (GeneralSecurityException e) {
            // quel frammento va perso
        }
    }

    @Override
    public void close() {
        chiusa = true;
        try {
            socket.close();
        } catch (IOException e) {
            // gia' chiusa
        }
    }
}
