package it.tascafono;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.TargetDataLine;
import org.slf4j.LoggerFactory;

/** Microfono e altoparlante di una chiamata. Il microfono e' aperto solo tra avvio e chiusura. */
public final class Audio implements AutoCloseable {
    /** 20 ms a 16 kHz, un byte per campione. */
    public static final int PEZZO = 320;

    private final Consumer<byte[]> invia;
    private final BlockingQueue<byte[]> arrivi = new ArrayBlockingQueue<>(12);
    private volatile boolean chiuso;
    volatile boolean muto;
    /** null finche' non si sa, poi se il dispositivo funziona */
    volatile Boolean microfono, altoparlante;
    volatile float livello;

    Audio(Consumer<byte[]> invia) {
        this.invia = invia;
        Thread.ofPlatform().daemon().name("TascaFono microfono").start(this::ascolta);
        Thread.ofPlatform().daemon().name("TascaFono altoparlante").start(this::suona);
    }

    private static AudioFormat formato(int hz) {
        return new AudioFormat(hz, 16, 1, true, false);
    }

    private void ascolta() {
        for (int k : new int[]{1, 3}) { // 16 kHz, oppure 48 kHz da ridurre
            try (TargetDataLine l = AudioSystem.getTargetDataLine(formato(16000 * k))) {
                l.open(formato(16000 * k), PEZZO * 2 * k * 5);
                l.start();
                microfono = true;
                byte[] b = new byte[PEZZO * 2 * k];
                while (!chiuso) {
                    int n = 0;
                    while (n < b.length && !chiuso) {
                        int letti = l.read(b, n, b.length - n);
                        if (letti <= 0) break;
                        n += letti;
                    }
                    if (n < b.length) break;
                    byte[] u = new byte[PEZZO];
                    double forza = 0;
                    for (int i = 0; i < PEZZO; i++) {
                        int s = 0;
                        for (int j = 0; j < k; j++) {
                            int q = (i * k + j) * 2;
                            s += (short) (b[q] & 255 | b[q + 1] << 8);
                        }
                        s /= k;
                        forza += (double) s * s;
                        u[i] = comprimi((short) s);
                    }
                    livello = muto ? 0 : (float) Math.min(1, Math.sqrt(forza / PEZZO) / 6000);
                    if (!muto && !chiuso) invia.accept(u);
                }
                return;
            } catch (LineUnavailableException | IllegalArgumentException | SecurityException e) {
                LoggerFactory.getLogger("TascaFono").info("Microfono a {} Hz non disponibile: {}", 16000 * k, e.toString());
            }
        }
        microfono = false;
    }

    private void suona() {
        for (int k : new int[]{1, 3}) {
            try (SourceDataLine l = AudioSystem.getSourceDataLine(formato(16000 * k))) {
                l.open(formato(16000 * k), PEZZO * 2 * k * 8);
                l.start();
                altoparlante = true;
                byte[] silenzio = new byte[PEZZO * 2 * k * 2];
                boolean fermo = true;
                while (!chiuso) {
                    byte[] u = arrivi.poll(200, TimeUnit.MILLISECONDS);
                    if (u == null) {
                        fermo = true;
                        continue;
                    }
                    if (fermo) l.write(silenzio, 0, silenzio.length); // piccolo margine contro gli scatti
                    fermo = false;
                    byte[] b = new byte[u.length * 2 * k];
                    for (int i = 0; i < u.length; i++) {
                        short s = espandi(u[i]);
                        for (int j = 0; j < k; j++) {
                            b[(i * k + j) * 2] = (byte) s;
                            b[(i * k + j) * 2 + 1] = (byte) (s >> 8);
                        }
                    }
                    l.write(b, 0, b.length);
                }
                return;
            } catch (LineUnavailableException | IllegalArgumentException e) {
                LoggerFactory.getLogger("TascaFono").info("Audio a {} Hz non disponibile: {}", 16000 * k, e.toString());
            } catch (InterruptedException e) {
                return;
            }
        }
        altoparlante = false;
    }

    void riproduci(byte[] u) {
        if (u.length != PEZZO) return;
        while (!arrivi.offer(u)) arrivi.poll(); // meglio perdere il vecchio che accumulare ritardo
    }

    @Override
    public void close() {
        chiuso = true;
    }

    /** Compressione logaritmica (mu-law): da 16 a 8 bit. */
    public static byte comprimi(short v) {
        int segno = v < 0 ? 0x80 : 0;
        int m = Math.min(Math.abs((int) v), 32635) + 132;
        int e = 24 - Integer.numberOfLeadingZeros(m);
        return (byte) ~(segno | e << 4 | m >> e + 3 & 15);
    }

    public static short espandi(byte b) {
        int u = ~b & 255, e = u >> 4 & 7;
        int m = ((u & 15) << 3) + 132 << e;
        return (short) ((u & 128) != 0 ? 132 - m : m - 132);
    }
}
