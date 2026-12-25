package it.tascafono.ponte;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;

/** Per usare il ponte senza server Minecraft: java -jar tascafono-ponte.jar [porta] */
public final class Avvio {
    private Avvio() {
    }

    public static void main(String[] a) throws IOException {
        int porta = a.length > 0 ? Integer.parseInt(a[0]) : 25590;
        Ponte ponte = new Ponte(true, 200);
        try (ServerSocket s = new ServerSocket(porta)) {
            System.out.println("Ponte TascaFono in ascolto sulla porta " + porta);
            while (true) {
                Socket c = s.accept();
                Thread.ofVirtual().start(() -> {
                    try (c) {
                        c.setTcpNoDelay(true);
                        c.setSoTimeout(45000);
                        ponte.servi(c.getInputStream(), c.getOutputStream(), c.getInetAddress().getHostAddress(), () -> {
                            try {
                                c.close();
                            } catch (IOException e) {
                                // gia' chiuso
                            }
                        });
                    } catch (IOException e) {
                        // connessione persa
                    }
                });
            }
        }
    }
}
