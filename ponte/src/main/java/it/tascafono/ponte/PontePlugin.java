package it.tascafono.ponte;

import io.netty.channel.Channel;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import net.kyori.adventure.key.Key;
import org.bukkit.plugin.java.JavaPlugin;

/** Aggancia il ponte alla porta del gioco: non serve aprirne un'altra. */
public final class PontePlugin extends JavaPlugin {
    private static final Key CHIAVE = Key.key("tascafono", "ponte");
    private static final String PACCHETTO = "io.papermc.paper.network.ChannelInitializeListener";
    private Ponte ponte;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        boolean verifica = getConfig().getBoolean("verifica-account", true);
        ponte = new Ponte(verifica, Math.max(1, getConfig().getInt("massimo-telefoni", 200)));
        try {
            Class<?> tipo = Class.forName(PACCHETTO);
            Ponte mio = ponte;
            Object ascolto = Proxy.newProxyInstance(tipo.getClassLoader(), new Class<?>[]{tipo}, (o, m, a) -> {
                if (m.getName().equals("afterInitChannel")) ((Channel) a[0]).pipeline().addFirst("tascafono", new Smistatore(mio));
                else if (m.getName().equals("equals")) return o == a[0];
                else if (m.getName().equals("hashCode")) return System.identityHashCode(o);
                else if (m.getName().equals("toString")) return "TascaFono";
                return null;
            });
            Method m = Class.forName(PACCHETTO + "Holder").getMethod("addListener", Key.class, tipo);
            m.invoke(null, CHIAVE, ascolto);
            getLogger().info("Ponte attivo sulla porta del gioco.");
            if (!verifica) getLogger().warning("verifica-account e' spento: chiunque puo' fingersi un altro giocatore!");
        } catch (ReflectiveOperationException e) {
            getLogger().severe("Questa versione di Paper non e' compatibile con il ponte: " + e);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        try {
            Class.forName(PACCHETTO + "Holder").getMethod("removeListener", Key.class).invoke(null, CHIAVE);
        } catch (ReflectiveOperationException e) {
            // non era agganciato
        }
        if (ponte != null) ponte.ferma();
    }
}
