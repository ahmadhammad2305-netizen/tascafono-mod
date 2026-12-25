package it.tascafono.rete;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

/** Messaggi tra telefono e ponte: 2 byte di lunghezza, 1 di tipo, poi i dati. */
public final class Protocollo {
    /** Il primo byte e' 0: nessun pacchetto di Minecraft inizia cosi'. */
    public static final byte[] FIRMA = {0, 'T', 'F', 'P', 1};
    public static final int MAX = 4096;

    public static final byte CIAO = 1, ENTRA = 2, DENTRO = 3, ERRORE = 4, RUBRICA = 5, PRESENZA = 6, CHIAMA = 7,
            SQUILLA = 8, RISPONDI = 9, IN_CORSO = 10, CHIUDI = 11, FINITA = 12, TESTO = 13, VOCE = 14, BATTITO = 15;

    private Protocollo() {
    }

    public interface Scrittura {
        void in(DataOutputStream o) throws IOException;
    }

    public static byte[] pacchetto(byte tipo, Scrittura s) {
        try {
            ByteArrayOutputStream b = new ByteArrayOutputStream(64);
            DataOutputStream o = new DataOutputStream(b);
            o.writeShort(0);
            o.writeByte(tipo);
            if (s != null) s.in(o);
            byte[] r = b.toByteArray();
            int n = r.length - 2;
            if (n > MAX) throw new IllegalArgumentException("pacchetto troppo grande");
            r[0] = (byte) (n >> 8);
            r[1] = (byte) n;
            return r;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static byte[] leggi(DataInputStream in) throws IOException {
        int n = in.readUnsignedShort();
        if (n < 1 || n > MAX) throw new IOException("pacchetto non valido");
        byte[] b = new byte[n];
        in.readFully(b);
        return b;
    }

    public static void blocco(DataOutputStream o, byte[] b) throws IOException {
        o.writeShort(b.length);
        o.write(b);
    }

    public static byte[] blocco(DataInputStream in, int max) throws IOException {
        int n = in.readUnsignedShort();
        if (n > max) throw new IOException("campo troppo lungo");
        byte[] b = new byte[n];
        in.readFully(b);
        return b;
    }

    public static boolean nomeValido(String n) {
        return n != null && n.matches("[A-Za-z0-9_]{2,16}");
    }

    /** Lega la verifica dell'account a questa sessione e a questa chiave. */
    public static String prova(String sfida, byte[] chiave) {
        try {
            MessageDigest d = MessageDigest.getInstance("SHA-1");
            d.update(("TascaFono|" + sfida + "|").getBytes(StandardCharsets.UTF_8));
            d.update(chiave);
            return HexFormat.of().formatHex(d.digest());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
