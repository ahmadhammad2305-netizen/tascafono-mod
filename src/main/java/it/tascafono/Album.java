package it.tascafono;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Foto su disco, in .minecraft/tascafono/foto. */
public final class Album {
    private static final Logger LOG = LoggerFactory.getLogger("TascaFono");
    private static final DateTimeFormatter NOME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss_SSS");
    private static final Map<Path, Identifier> TEXTURE = new HashMap<>();
    private static int contatore;
    private static List<Path> elenco;

    private Album() {
    }

    static Path cartella() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("tascafono").resolve("foto");
    }

    static void salva(NativeImage foto) {
        Path file = cartella().resolve(LocalDateTime.now().format(NOME) + ".png");
        CompletableFuture.runAsync(() -> {
            try (foto) {
                Files.createDirectories(file.getParent());
                foto.writeToFile(file);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }).whenComplete((v, errore) -> {
            if (errore != null) LOG.error("Foto non salvata", errore);
            Minecraft.getInstance().execute(() -> elenco = null);
        });
    }

    /** Dalla piu' recente. */
    public static List<Path> foto() {
        if (elenco == null) {
            List<Path> l = new ArrayList<>();
            if (Files.isDirectory(cartella())) {
                try (Stream<Path> s = Files.list(cartella())) {
                    s.filter(p -> p.toString().endsWith(".png")).forEach(l::add);
                } catch (IOException e) {
                    LOG.warn("Galleria illeggibile", e);
                }
            }
            l.sort(Collections.reverseOrder());
            elenco = l;
        }
        return elenco;
    }

    static void cancella(Path p) {
        try {
            Files.deleteIfExists(p);
        } catch (IOException e) {
            LOG.warn("Foto non cancellata", e);
        }
        Identifier id = TEXTURE.remove(p);
        if (id != null) Minecraft.getInstance().getTextureManager().release(id);
        elenco = null;
    }

    /** Texture della foto, oppure null se il file non si legge. */
    static Identifier texture(Path p) {
        if (TEXTURE.containsKey(p)) return TEXTURE.get(p);
        if (TEXTURE.size() >= 24) libera();
        Identifier id = null;
        try (InputStream in = Files.newInputStream(p)) {
            NativeImage img = NativeImage.read(in);
            id = TascaFonoClient.id("foto/" + contatore++);
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "foto TascaFono", img));
        } catch (IOException e) {
            LOG.warn("Foto illeggibile: {}", p, e);
        }
        TEXTURE.put(p, id);
        return id;
    }

    static void libera() {
        for (Identifier id : TEXTURE.values()) {
            if (id != null) Minecraft.getInstance().getTextureManager().release(id);
        }
        TEXTURE.clear();
        elenco = null;
    }
}
