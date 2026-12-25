package it.tascafono.rete;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import java.util.Locale;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Cifratura tra due telefoni: X25519 per la chiave, AES-GCM per voce e testi. Il ponte inoltra solo dati cifrati. */
public final class Cifra {
    private static final SecureRandom CASO = new SecureRandom();
    private final SecretKeySpec chiave;

    public Cifra(KeyPair mia, byte[] altra) throws GeneralSecurityException {
        KeyAgreement a = KeyAgreement.getInstance("X25519");
        a.init(mia.getPrivate());
        a.doPhase(KeyFactory.getInstance("X25519").generatePublic(new X509EncodedKeySpec(altra)), true);
        byte[] m = mia.getPublic().getEncoded();
        boolean prima = Arrays.compare(m, altra) < 0;
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        d.update("TascaFono v1".getBytes(StandardCharsets.UTF_8));
        d.update(a.generateSecret());
        d.update(prima ? m : altra);
        d.update(prima ? altra : m);
        chiave = new SecretKeySpec(d.digest(), 0, 16, "AES");
    }

    public static KeyPair nuovaChiave() throws GeneralSecurityException {
        return KeyPairGenerator.getInstance("X25519").generateKeyPair();
    }

    private static byte[] contesto(byte tipo, String mittente) {
        return (tipo + "|" + mittente.toLowerCase(Locale.ROOT)).getBytes(StandardCharsets.UTF_8);
    }

    public byte[] chiudi(byte tipo, String mittente, byte[] dati) throws GeneralSecurityException {
        byte[] n = new byte[12];
        CASO.nextBytes(n);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, chiave, new GCMParameterSpec(128, n));
        c.updateAAD(contesto(tipo, mittente));
        byte[] x = c.doFinal(dati);
        return ByteBuffer.allocate(12 + x.length).put(n).put(x).array();
    }

    public byte[] apri(byte tipo, String mittente, byte[] dati) throws GeneralSecurityException {
        if (dati.length < 28) throw new GeneralSecurityException("troppo corto");
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, chiave, new GCMParameterSpec(128, dati, 0, 12));
        c.updateAAD(contesto(tipo, mittente));
        return c.doFinal(dati, 12, dati.length - 12);
    }
}
