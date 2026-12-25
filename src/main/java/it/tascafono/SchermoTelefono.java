package it.tascafono;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;

/** Il telefono aperto davanti al giocatore. */
public final class SchermoTelefono extends Screen {
    public enum Pagina { HOME, GALLERIA, FOTO, NOTE, NOTA, RUBRICA, CHAT, AGGIUNGI, PONTE, CHIAMATA }

    private record Zona(int x, int y, int w, int h, Runnable azione) {
        boolean dentro(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private static final int W = 134, H = 226;

    private final List<Zona> zone = new ArrayList<>();
    private Pagina pagina = Pagina.HOME;
    private int scorri;
    private Path aperta;
    private boolean conferma;
    private int nota = -1;
    private MultiLineEditBox editor;
    private EditBox campo;
    private String persona = "", errore = "";
    /** angolo dello schermo (dentro il guscio) */
    private int sx, sy;
    private static final int SW = W - 14, SH = H - 36;
    private int mx, my;

    public SchermoTelefono() {
        super(Component.literal("TascaFono"));
        if (Telefonia.chiamata != Telefonia.Chiamata.NESSUNA) pagina = Pagina.CHIAMATA;
    }

    @Override
    protected void init() {
        sx = (width - W) / 2 + 7;
        sy = (height - H) / 2 + 9;
        String testo = editor == null ? null : editor.getValue();
        editor = null;
        if (pagina == Pagina.NOTA) creaEditor(testo == null ? testoNota() : testo);
        String scritto = campo == null ? null : campo.getValue();
        creaCampo(scritto);
    }

    /** La casella di testo delle pagine che ne hanno una. */
    private void creaCampo(String testo) {
        campo = null;
        int y = switch (pagina) {
            case CHAT -> sy + SH - 15;
            case AGGIUNGI, PONTE -> sy + 53;
            default -> -1;
        };
        if (y < 0) return;
        campo = new EditBox(font, sx + 11, y, SW - 22 - (pagina == Pagina.CHAT ? 14 : 0), 10, Component.literal("Testo"));
        campo.setBordered(false);
        campo.setTextShadow(false);
        campo.setTextColor(Tinte.NOTTE);
        campo.setMaxLength(pagina == Pagina.CHAT ? 256 : pagina == Pagina.PONTE ? 100 : 16);
        campo.setValue(testo != null ? testo : pagina == Pagina.PONTE ? Telefonia.ponte() : "");
        addRenderableWidget(campo);
        setInitialFocus(campo);
    }

    private void conferma() {
        if (campo == null) return;
        String t = campo.getValue();
        switch (pagina) {
            case CHAT -> {
                if (Telefonia.scrivi(persona, t)) campo.setValue("");
            }
            case AGGIUNGI -> {
                errore = Telefonia.aggiungi(t);
                if (errore == null) vai(Pagina.RUBRICA);
            }
            case PONTE -> Telefonia.imposta(t);
            default -> {
            }
        }
    }

    public void apriChat(String chi) {
        persona = chi;
        vai(Pagina.CHAT);
    }

    boolean staLeggendo(String chi) {
        return pagina == Pagina.CHAT && persona.equalsIgnoreCase(chi);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int x, int y, float t) {
        g.fill(0, 0, width, height, 0x50081218);
    }

    // ---------------------------------------------------------------- navigazione

    public void vai(Pagina p) {
        if (pagina == Pagina.NOTA) salvaNota();
        pagina = p;
        scorri = 0;
        conferma = false;
        clearWidgets();
        editor = null;
        errore = "";
        if (p == Pagina.NOTA) creaEditor(testoNota());
        creaCampo(null);
    }

    private void indietro() {
        switch (pagina) {
            case HOME -> onClose();
            case FOTO -> vai(Pagina.GALLERIA);
            case NOTA -> vai(Pagina.NOTE);
            case CHAT, AGGIUNGI, PONTE -> vai(Pagina.RUBRICA);
            default -> vai(Pagina.HOME);
        }
    }

    public void apriNota(int i) {
        if (pagina == Pagina.NOTA) salvaNota();
        pagina = Pagina.HOME;
        nota = i;
        vai(Pagina.NOTA);
    }

    private String testoNota() {
        return nota >= 0 && nota < Appunti.tutte().size() ? Appunti.tutte().get(nota) : "";
    }

    private void creaEditor(String testo) {
        editor = MultiLineEditBox.builder().setX(sx + 5).setY(sy + 30).setPlaceholder(Component.literal("Scrivi qui…"))
                .setTextColor(Tinte.NOTTE).setCursorColor(Tinte.CORALLO).setTextShadow(false)
                .setShowBackground(false).setShowDecorations(false)
                .build(font, SW - 12, SH - 38, Component.literal("Nota"));
        editor.setCharacterLimit(2000);
        editor.setValue(testo);
        addRenderableWidget(editor);
        setInitialFocus(editor);
    }

    private void salvaNota() {
        if (editor == null) return;
        String t = editor.getValue().strip();
        List<String> l = Appunti.tutte();
        boolean esiste = nota >= 0 && nota < l.size();
        if (esiste && t.isEmpty()) l.remove(nota);
        else if (esiste && !t.equals(l.get(nota))) l.set(nota, t);
        else if (!esiste && !t.isEmpty()) l.addFirst(t);
        else return;
        Appunti.salva();
    }

    @Override
    public void removed() {
        if (pagina == Pagina.NOTA) salvaNota();
        Album.libera();
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doppio) {
        if (e.button() == 0) {
            for (int i = zone.size() - 1; i >= 0; i--) {
                Zona z = zone.get(i);
                if (z.dentro(e.x(), e.y())) {
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.5f, .3f));
                    z.azione.run();
                    return true;
                }
            }
        }
        return super.mouseClicked(e, doppio);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (pagina == Pagina.GALLERIA || pagina == Pagina.NOTE || pagina == Pagina.RUBRICA) {
            scorri = Math.max(0, scorri - (int) Math.signum(dy));
            return true;
        }
        return super.mouseScrolled(x, y, dx, dy);
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (campo != null && (e.key() == 257 || e.key() == 335)) {
            conferma();
            return true;
        }
        if (pagina != Pagina.NOTA && campo == null && TascaFonoClient.tasto.matches(e)) {
            onClose();
            return true;
        }
        return super.keyPressed(e);
    }

    private boolean zona(int x, int y, int w, int h, Runnable r) {
        Zona z = new Zona(x, y, w, h, r);
        zone.add(z);
        return z.dentro(mx, my);
    }

    // ---------------------------------------------------------------- disegno

    @Override
    public void render(GuiGraphics g, int x, int y, float t) {
        mx = x;
        my = y;
        zone.clear();
        if (pagina == Pagina.CHIAMATA && Telefonia.chiamata == Telefonia.Chiamata.NESSUNA) vai(Pagina.RUBRICA);
        int px = sx - 7, py = sy - 9;

        // guscio
        Tinte.tondo(g, px + 2, py + 3, W, H, 10, 0x60000000);
        boolean sopra = zona(px + W, py + 50, 6, 30, this::spegni);
        g.fill(px + W - 1, py + 52, px + W + (sopra ? 2 : 3), py + 78, Tinte.CORALLO);
        if (sopra) g.setTooltipForNextFrame(font, Component.literal("Metti in tasca"), x, y);
        Tinte.tondo(g, px, py, W, H, 10, Tinte.SABBIA_SCURA);
        Tinte.tondo(g, px + 1, py + 1, W - 2, H - 2, 9, Tinte.SABBIA);
        Tinte.tondo(g, sx - 1, sy - 1, SW + 2, SH + 2, 5, 0xFF07141A);
        // tasto indietro, nel mento
        int bx = px + W / 2 - 8, by = sy + SH + 6;
        boolean su = zona(bx - 4, by - 3, 24, 20, this::indietro);
        Tinte.tondo(g, bx, by, 16, 14, 4, su ? Tinte.CORALLO_SCURO : Tinte.CORALLO);
        g.fill(bx + 5, by + 6, bx + 11, by + 8, Tinte.CARTA);
        g.fill(bx + 6, by + 5, bx + 7, by + 9, Tinte.CARTA);
        g.fill(bx + 7, by + 4, bx + 8, by + 10, Tinte.CARTA);

        g.enableScissor(sx, sy, sx + SW, sy + SH);
        boolean chiaro = pagina == Pagina.NOTE || pagina == Pagina.NOTA;
        g.fill(sx, sy, sx + SW, sy + SH, chiaro ? Tinte.CARTA : Tinte.NOTTE);
        switch (pagina) {
            case HOME -> home(g);
            case GALLERIA -> galleria(g);
            case FOTO -> foto(g);
            case NOTE -> note(g);
            case NOTA -> nota(g);
            case RUBRICA -> rubrica(g);
            case CHAT -> chat(g);
            case AGGIUNGI -> modulo(g, "Nuovo contatto", "Nome Minecraft", "Aggiungi");
            case PONTE -> modulo(g, "Ponte", "Indirizzo del server", "Collega");
            case CHIAMATA -> chiamata(g);
        }
        g.disableScissor();
        super.render(g, x, y, t);
    }

    private String corto(String s, int largo) {
        if (font.width(s) <= largo) return s;
        return font.plainSubstrByWidth(s, largo - font.width("…")).stripTrailing() + "…";
    }

    private void spegni() {
        onClose();
        TascaFonoClient.inMano = false;
    }

    private String orario() {
        long t = (minecraft.level.getDayTime() + 6000) % 24000;
        return String.format("%02d:%02d", t / 1000, t % 1000 * 60 / 1000);
    }

    private void home(GuiGraphics g) {
        // cielo che segue l'ora del gioco
        long t = minecraft.level.getDayTime() % 24000;
        boolean notte = t > 13000 && t < 23000, tramonto = t > 11500 && t <= 13000 || t >= 23000;
        g.fillGradient(sx, sy, sx + SW, sy + 62, notte ? 0xFF14223F : tramonto ? 0xFFB3563F : 0xFF2E7F8C, Tinte.NOTTE);
        Tinte.testo(g, font, orario(), sx + 8, sy + 10, 2.6f, Tinte.CARTA);
        String meteo = minecraft.level.isThundering() ? "Temporale" : minecraft.level.isRaining() ? "Pioggia" : notte ? "Notte serena" : "Sereno";
        Tinte.testo(g, font, "Giorno " + (minecraft.level.getDayTime() / 24000 + 1) + " · " + meteo, sx + 9, sy + 36, .8f, 0xFFD5E3E0);

        int x = sx + 6, y = sy + 52, w = SW - 12, m = (w - 5) / 2;

        // fotocamera: riquadro largo con obiettivo
        boolean su = zona(x, y, w, 42, () -> Fotocamera.apri(false));
        Tinte.tondo(g, x, y, w, 42, 5, su ? 0xFFF07A60 : Tinte.CORALLO);
        int cx = x + w - 24, cy = y + 21;
        Tinte.tondo(g, cx - 15, cy - 15, 30, 30, 15, Tinte.SABBIA);
        Tinte.tondo(g, cx - 11, cy - 11, 22, 22, 11, Tinte.NOTTE);
        Tinte.tondo(g, cx - 7, cy - 7, 14, 14, 7, Tinte.PETROLIO);
        g.fill(cx - 4, cy - 5, cx - 1, cy - 2, Tinte.CARTA);
        Tinte.testo(g, font, "Fotocamera", x + 7, y + 28, .9f, Tinte.CARTA);

        // selfie: faccina
        int y2 = y + 47;
        su = zona(x, y2, m, 44, () -> Fotocamera.apri(true));
        Tinte.tondo(g, x, y2, m, 44, 5, su ? 0xFFFFCB68 : Tinte.MIELE);
        int fx = x + m / 2;
        g.fill(fx - 9, y2 + 9, fx - 5, y2 + 14, Tinte.NOTTE);
        g.fill(fx + 5, y2 + 9, fx + 9, y2 + 14, Tinte.NOTTE);
        g.fill(fx - 6, y2 + 20, fx + 6, y2 + 22, Tinte.NOTTE);
        g.fill(fx - 8, y2 + 18, fx - 6, y2 + 20, Tinte.NOTTE);
        g.fill(fx + 6, y2 + 18, fx + 8, y2 + 20, Tinte.NOTTE);
        Tinte.testo(g, font, "Selfie", x + 6, y2 + 32, .9f, Tinte.NOTTE);

        // galleria: ultima foto
        int gx = x + m + 5, gw = w - m - 5;
        su = zona(gx, y2, gw, 44, () -> vai(Pagina.GALLERIA));
        Tinte.tondo(g, gx, y2, gw, 44, 5, su ? 0xFF2C6877 : Tinte.PETROLIO);
        List<Path> l = Album.foto();
        Identifier id = l.isEmpty() ? null : Album.texture(l.getFirst());
        if (id != null) {
            g.blit(RenderPipelines.GUI_TEXTURED, id, gx + 2, y2 + 2, 0, 190, gw - 4, 40, 480, 480 * 40 / (gw - 4), 480, 640);
            g.fillGradient(gx + 2, y2 + 24, gx + gw - 2, y2 + 42, 0x00081218, 0xD0081218);
        }
        Tinte.testo(g, font, "Galleria", gx + 6, y2 + 32, .9f, Tinte.CARTA);

        // note: foglio a righe con l'ultima nota
        int y3 = y2 + 49;
        su = zona(x, y3, m, 36, () -> vai(Pagina.NOTE));
        Tinte.tondo(g, x, y3, m, 36, 5, su ? 0xFFFFFFFF : Tinte.CARTA);
        for (int i = 0; i < 2; i++) g.fill(x + 6, y3 + 23 + i * 7, x + m - 6, y3 + 24 + i * 7, 0x301F4E5A);
        Tinte.testo(g, font, "Note", x + 6, y3 + 5, .9f, Tinte.CORALLO_SCURO);
        List<String> n = Appunti.tutte();
        String ultima = n.isEmpty() ? "Vuote" : n.getFirst().lines().findFirst().orElse("");
        Tinte.testo(g, font, corto(ultima, (int) ((m - 12) / .7f)), x + 6, y3 + 17, .7f, Tinte.NOTTE);

        // rubrica: due fumetti, con il pallino dei messaggi nuovi
        su = zona(gx, y3, gw, 36, () -> vai(Telefonia.chiamata == Telefonia.Chiamata.NESSUNA ? Pagina.RUBRICA : Pagina.CHIAMATA));
        Tinte.tondo(g, gx, y3, gw, 36, 5, su ? 0xFF8AD6CC : Tinte.ACQUA);
        Tinte.tondo(g, gx + 7, y3 + 6, 20, 11, 4, Tinte.CARTA);
        Tinte.tondo(g, gx + 21, y3 + 10, 20, 11, 4, Tinte.PETROLIO);
        for (int i = 0; i < 3; i++) g.fill(gx + 26 + i * 4, y3 + 15, gx + 28 + i * 4, y3 + 17, Tinte.CARTA);
        Tinte.testo(g, font, "Rubrica", gx + 6, y3 + 25, .9f, Tinte.NOTTE);
        if (!Telefonia.daLeggere.isEmpty()) {
            Tinte.tondo(g, gx + gw - 15, y3 + 4, 11, 11, 5, Tinte.CORALLO);
            Tinte.centrato(g, font, String.valueOf(Telefonia.daLeggere.size()), gx + gw - 9, y3 + 6, .8f, Tinte.CARTA);
        }
    }

    // ---------------------------------------------------------------- rubrica, messaggi, chiamate

    private void iniziale(GuiGraphics g, String nome, int cx, int cy, int r) {
        int[] tinte = {Tinte.CORALLO, Tinte.MIELE, Tinte.ACQUA, 0xFF9C7BC9, 0xFF6E9FD6};
        Tinte.tondo(g, cx - r, cy - r, r * 2, r * 2, r, tinte[Math.floorMod(nome.toLowerCase().hashCode(), tinte.length)]);
        float scala = r / 7f;
        Tinte.centrato(g, font, nome.substring(0, 1).toUpperCase(), cx, Math.round(cy - 4 * scala), scala, Tinte.NOTTE);
    }

    private void rubrica(GuiGraphics g) {
        titolo(g, "Rubrica", Tinte.CARTA);
        bottone(g, "+", sx + SW - 24, sy + 7, 18, Tinte.CORALLO, Tinte.CARTA, () -> vai(Pagina.AGGIUNGI));
        List<String> l = Telefonia.rubrica();
        if (l.isEmpty()) {
            Tinte.centrato(g, font, "Aggiungi un amico con +", sx + SW / 2, sy + 76, .8f, Tinte.GRIGIO);
            Tinte.centrato(g, font, "Anche lui deve aggiungere te", sx + SW / 2, sy + 88, .7f, Tinte.GRIGIO);
        }
        scorri = Math.min(scorri, Math.max(0, l.size() - 5));
        for (int i = scorri; i < l.size() && i < scorri + 5; i++) {
            String n = l.get(i);
            int y = sy + 27 + (i - scorri) * 27;
            boolean su = zona(sx + 5, y, SW - 10, 24, () -> apriChat(n));
            Tinte.tondo(g, sx + 5, y, SW - 10, 24, 5, su ? 0xFF1E3A46 : 0xFF182F3A);
            iniziale(g, n, sx + 17, y + 12, 8);
            Tinte.testo(g, font, corto(n, SW - 40), sx + 29, y + 5, .9f, Tinte.CARTA);
            boolean on = Telefonia.online(n);
            Tinte.testo(g, font, on ? "In linea" : "Non raggiungibile", sx + 29, y + 15, .7f, on ? Tinte.ACQUA : Tinte.GRIGIO);
            if (Telefonia.daLeggere.contains(n.toLowerCase(java.util.Locale.ROOT))) Tinte.tondo(g, sx + SW - 16, y + 9, 6, 6, 3, Tinte.CORALLO);
        }
        // stato del ponte, si tocca per cambiarlo
        String stato = Telefonia.collegato ? "Ponte collegato" : Telefonia.ponte().isEmpty() ? "Imposta il ponte"
                : Telefonia.problema.isEmpty() ? "Mi collego…" : Telefonia.problema;
        int y = sy + SH - 19;
        boolean su = zona(sx + 5, y, SW - 10, 14, () -> vai(Pagina.PONTE));
        Tinte.tondo(g, sx + 5, y, SW - 10, 14, 4, su ? 0xFF2C6877 : Tinte.PETROLIO);
        Tinte.tondo(g, sx + 10, y + 5, 4, 4, 2, Telefonia.collegato ? Tinte.ACQUA : Tinte.CORALLO);
        Tinte.testo(g, font, corto(stato, (int) ((SW - 30) / .8f)), sx + 18, y + 4, .8f, Tinte.CARTA);
    }

    private void modulo(GuiGraphics g, String titolo, String etichetta, String fatto) {
        titolo(g, titolo, Tinte.CARTA);
        Tinte.testo(g, font, etichetta, sx + 7, sy + 36, .8f, Tinte.GRIGIO);
        Tinte.tondo(g, sx + 5, sy + 47, SW - 10, 20, 4, Tinte.CARTA);
        bottone(g, fatto, sx + 5, sy + 73, SW - 10, Tinte.CORALLO, Tinte.CARTA, this::conferma);
        String sotto;
        if (pagina == Pagina.AGGIUNGI) {
            sotto = errore == null || errore.isEmpty() ? "Vi potete sentire solo se vi aggiungete a vicenda." : errore;
        } else {
            sotto = Telefonia.collegato ? "Collegato! Funziona anche se giochi su un altro server."
                    : !Telefonia.problema.isEmpty() ? Telefonia.problema
                    : Telefonia.ponte().isEmpty() ? "Tu e i tuoi amici dovete usare lo stesso indirizzo. Chi gestisce il ponte vede chi chiama chi, ma non cosa vi dite." : "Mi collego…";
        }
        int y = sy + 94;
        for (FormattedCharSequence r : font.split(Component.literal(sotto), (int) ((SW - 14) / .8f))) {
            g.pose().pushMatrix();
            g.pose().translate(sx + 7, y);
            g.pose().scale(.8f, .8f);
            g.drawString(font, r, 0, 0, Tinte.GRIGIO, false);
            g.pose().popMatrix();
            y += 9;
        }
    }

    private void chat(GuiGraphics g) {
        Telefonia.daLeggere.remove(persona.toLowerCase(java.util.Locale.ROOT));
        boolean on = Telefonia.online(persona);
        List<Telefonia.Messaggio> l = Telefonia.messaggi(persona);
        // dal basso verso l'alto
        g.enableScissor(sx, sy + 26, sx + SW, sy + SH - 23);
        int y = sy + SH - 26, largo = SW - 34;
        for (int i = l.size() - 1; i >= 0 && y > sy + 26; i--) {
            Telefonia.Messaggio m = l.get(i);
            List<FormattedCharSequence> righe = font.split(Component.literal(m.testo), (int) (largo / .8f));
            int w = 0;
            for (FormattedCharSequence r : righe) w = Math.max(w, (int) Math.ceil(font.width(r) * .8f));
            int h = righe.size() * 8 + 6;
            y -= h;
            int x = m.mio ? sx + SW - 5 - w - 8 : sx + 5;
            Tinte.tondo(g, x, y, w + 8, h, 4, m.mio ? Tinte.ACQUA : Tinte.CARTA);
            for (int k = 0; k < righe.size(); k++) {
                g.pose().pushMatrix();
                g.pose().translate(x + 4, y + 4 + k * 8);
                g.pose().scale(.8f, .8f);
                g.drawString(font, righe.get(k), 0, 0, Tinte.NOTTE, false);
                g.pose().popMatrix();
            }
            y -= 3;
        }
        g.disableScissor();
        if (l.isEmpty()) Tinte.centrato(g, font, on ? "Scrivi il primo messaggio" : "Non è in linea", sx + SW / 2, sy + 84, .8f, Tinte.GRIGIO);

        g.fill(sx, sy, sx + SW, sy + 25, 0xFF182F3A);
        iniziale(g, persona, sx + 13, sy + 12, 8);
        Tinte.testo(g, font, corto(persona, SW - 62), sx + 25, sy + 5, .8f, Tinte.CARTA);
        Tinte.testo(g, font, on ? "In linea" : "Assente", sx + 25, sy + 14, .7f, on ? Tinte.ACQUA : Tinte.GRIGIO);
        if (conferma || !on) {
            bottone(g, conferma ? "Sicuro?" : "Rimuovi", sx + SW - 41, sy + 6, 37, 0xFF2A4754, Tinte.CARTA, () -> {
                if (!conferma) {
                    conferma = true;
                    return;
                }
                Telefonia.rimuovi(persona);
                vai(Pagina.RUBRICA);
            });
        } else {
            bottone(g, "Chiama", sx + SW - 41, sy + 6, 37, Tinte.CORALLO, Tinte.CARTA, () -> {
                Telefonia.chiama(persona);
                if (Telefonia.chiamata != Telefonia.Chiamata.NESSUNA) vai(Pagina.CHIAMATA);
            });
        }
        Tinte.tondo(g, sx + 5, sy + SH - 20, SW - 10, 16, 5, on ? Tinte.CARTA : Tinte.GRIGIO);
        bottone(g, ">", sx + SW - 20, sy + SH - 19, 14, on ? Tinte.CORALLO : Tinte.GRIGIO, Tinte.CARTA, this::conferma);
    }

    private void chiamata(GuiGraphics g) {
        g.fillGradient(sx, sy, sx + SW, sy + SH, Tinte.PETROLIO, Tinte.NOTTE);
        int cx = sx + SW / 2;
        boolean parla = Telefonia.chiamata == Telefonia.Chiamata.IN_CORSO;
        if (parla) {
            int r = 26 + Math.round(Telefonia.livello() * 8);
            Tinte.tondo(g, cx - r, sy + 62 - r, r * 2, r * 2, r, 0x406FC3B8);
        }
        iniziale(g, Telefonia.conChi, cx, sy + 62, 24);
        Tinte.centrato(g, font, Telefonia.conChi, cx, sy + 98, 1.1f, Tinte.CARTA);
        Tinte.centrato(g, font, switch (Telefonia.chiamata) {
            case IN_ARRIVO -> "Ti sta chiamando";
            case IN_USCITA -> "Sta squillando…";
            default -> Telefonia.durata();
        }, cx, sy + 112, .9f, Tinte.ACQUA);
        if (Telefonia.senzaMicrofono()) Tinte.centrato(g, font, "Microfono non trovato", cx, sy + 126, .8f, Tinte.MIELE);
        int y = sy + SH - 38, m = (SW - 20) / 2;
        switch (Telefonia.chiamata) {
            case IN_ARRIVO -> {
                bottone(g, "Rifiuta", sx + 7, y, m, Tinte.CORALLO, Tinte.CARTA, Telefonia::riaggancia);
                bottone(g, "Rispondi", sx + 13 + m, y, m, Tinte.ACQUA, Tinte.NOTTE, Telefonia::rispondi);
            }
            case IN_CORSO -> {
                bottone(g, Telefonia.muto() ? "Riattiva" : "Muto", sx + 7, y, m, Telefonia.muto() ? Tinte.MIELE : Tinte.CARTA, Tinte.NOTTE, Telefonia::cambiaMuto);
                bottone(g, "Chiudi", sx + 13 + m, y, m, Tinte.CORALLO, Tinte.CARTA, Telefonia::riaggancia);
            }
            default -> bottone(g, "Annulla", sx + 20, y, SW - 40, Tinte.CORALLO, Tinte.CARTA, Telefonia::riaggancia);
        }
    }

    private void titolo(GuiGraphics g, String s, int c) {
        Tinte.testo(g, font, s, sx + 7, sy + 9, 1.4f, c);
    }

    private void bottone(GuiGraphics g, String s, int x, int y, int w, int fondo, int testo, Runnable r) {
        boolean su = zona(x, y, w, 14, r);
        Tinte.tondo(g, x, y, w, 14, 4, fondo);
        if (su) Tinte.tondo(g, x, y, w, 14, 4, 0x30FFFFFF);
        Tinte.centrato(g, font, s, x + w / 2, y + 4, .8f, testo);
    }

    private void galleria(GuiGraphics g) {
        titolo(g, "Galleria", Tinte.CARTA);
        List<Path> l = Album.foto();
        if (l.isEmpty()) {
            Tinte.centrato(g, font, "Nessuna foto", sx + SW / 2, sy + 80, 1f, Tinte.GRIGIO);
            bottone(g, "Scatta la prima", sx + 20, sy + 98, SW - 40, Tinte.CORALLO, Tinte.CARTA, () -> Fotocamera.apri(false));
            return;
        }
        int lw = (SW - 16) / 3, lh = lw * 4 / 3, righe = (l.size() + 2) / 3;
        scorri = Math.min(scorri, Math.max(0, righe - 3));
        for (int i = scorri * 3; i < l.size() && i < scorri * 3 + 9; i++) {
            int k = i - scorri * 3, x = sx + 5 + k % 3 * (lw + 3), y = sy + 28 + k / 3 * (lh + 3);
            Path p = l.get(i);
            boolean su = zona(x, y, lw, lh, () -> {
                aperta = p;
                vai(Pagina.FOTO);
            });
            immagine(g, p, x, y, lw, lh);
            if (su) g.renderOutline(x, y, lw, lh, Tinte.MIELE);
        }
        Tinte.testo(g, font, l.size() + " foto", sx + 7, sy + SH - 11, .8f, Tinte.GRIGIO);
    }

    private void immagine(GuiGraphics g, Path p, int x, int y, int w, int h) {
        Identifier id = Album.texture(p);
        if (id == null) g.fill(x, y, x + w, y + h, Tinte.PETROLIO);
        else g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0, 0, w, h, 480, 640, 480, 640);
    }

    private void foto(GuiGraphics g) {
        int w = SW - 4, h = w * 4 / 3;
        immagine(g, aperta, sx + 2, sy + 2, w, h);
        String nome = aperta.getFileName().toString();
        String data = nome.length() >= 16 ? nome.substring(8, 10) + "/" + nome.substring(5, 7) + "/" + nome.substring(0, 4)
                + "  " + nome.substring(11, 16).replace('.', ':') : nome;
        Tinte.centrato(g, font, data, sx + SW / 2, sy + h + 7, .8f, Tinte.GRIGIO);
        int y = sy + SH - 18, m = (SW - 14) / 2;
        bottone(g, "Cartella", sx + 5, y, m, Tinte.PETROLIO, Tinte.CARTA, () -> Util.getPlatform().openPath(Album.cartella()));
        bottone(g, conferma ? "Sicuro?" : "Cancella", sx + 9 + m, y, m, Tinte.CORALLO, Tinte.CARTA, () -> {
            if (!conferma) {
                conferma = true;
                return;
            }
            Album.cancella(aperta);
            vai(Pagina.GALLERIA);
        });
    }

    private void note(GuiGraphics g) {
        titolo(g, "Note", Tinte.CORALLO_SCURO);
        bottone(g, "+ Nuova", sx + SW - 46, sy + 7, 40, Tinte.CORALLO, Tinte.CARTA, () -> apriNota(-1));
        List<String> l = Appunti.tutte();
        if (l.isEmpty()) Tinte.centrato(g, font, "Ancora nessuna nota", sx + SW / 2, sy + 84, .9f, Tinte.GRIGIO);
        scorri = Math.min(scorri, Math.max(0, l.size() - 6));
        for (int i = scorri; i < l.size() && i < scorri + 6; i++) {
            int n = i, y = sy + 28 + (i - scorri) * 26;
            boolean su = zona(sx + 5, y, SW - 10, 23, () -> apriNota(n));
            Tinte.tondo(g, sx + 5, y, SW - 10, 23, 4, su ? 0xFFFFFFFF : 0xFFECE1CA);
            g.fill(sx + 5, y + 5, sx + 7, y + 18, Tinte.CORALLO);
            List<String> r = l.get(i).lines().toList();
            Tinte.testo(g, font, corto(r.getFirst(), SW - 26), sx + 12, y + 4, .9f, Tinte.NOTTE);
            String sotto = r.size() > 1 ? r.get(1) : l.get(i).length() + " caratteri";
            Tinte.testo(g, font, corto(sotto, SW - 10), sx + 12, y + 14, .7f, 0xFF6E7F80);
        }
    }

    private void nota(GuiGraphics g) {
        titolo(g, "Nota", Tinte.CORALLO_SCURO);
        bottone(g, conferma ? "Sicuro?" : "Cancella", sx + SW - 46, sy + 7, 40, 0xFFECE1CA, Tinte.CORALLO_SCURO, () -> {
            if (!conferma) {
                conferma = true;
                return;
            }
            editor.setValue("");
            vai(Pagina.NOTE);
        });
        for (int y = sy + 43; y < sy + SH - 8; y += 9) g.fill(sx + 7, y, sx + SW - 7, y + 1, 0x201F4E5A);
    }
}
