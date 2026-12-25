package it.tascafono;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import org.slf4j.LoggerFactory;

/** Note su disco, in .minecraft/tascafono/note.json. */
public final class Appunti {
    private static List<String> note;

    private Appunti() {
    }

    private static Path file() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("tascafono").resolve("note.json");
    }

    public static List<String> tutte() {
        if (note == null) {
            note = new ArrayList<>();
            try {
                if (Files.exists(file())) {
                    String[] l = new Gson().fromJson(Files.readString(file()), String[].class);
                    if (l != null) for (String s : l) if (s != null) note.add(s);
                }
            } catch (IOException | JsonParseException e) {
                LoggerFactory.getLogger("TascaFono").warn("Note illeggibili: ne tengo una copia", e);
                try {
                    Files.move(file(), file().resolveSibling("note-rovinate.json"), StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException ignorata) {
                    // il file resta dov'e'
                }
            }
        }
        return note;
    }

    static void salva() {
        try {
            Files.createDirectories(file().getParent());
            Path tmp = file().resolveSibling("note.json.tmp");
            Files.writeString(tmp, new Gson().toJson(tutte()));
            Files.move(tmp, file(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LoggerFactory.getLogger("TascaFono").error("Note non salvate", e);
        }
    }
}
