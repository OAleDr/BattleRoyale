package br.com.laboon.battleroyale.config;

import br.com.laboon.battleroyale.util.Text;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.time.Duration;
import java.util.Collection;
import java.util.List;

/**
 * messages.yml: todas as mensagens em MiniMessage com placeholders {@code <chave>}. Chave ausente aparece como a
 * própria chave (fácil de achar e corrigir).
 */
public final class Messages {

    private final ConfigurationSection yaml;
    private final String prefix;

    public Messages(ConfigurationSection yaml) {
        this.yaml = yaml == null ? new YamlConfiguration() : yaml;
        this.prefix = text("prefix", "");
    }

    public String raw(String key) {
        return text(key, key);
    }

    /**
     * Texto da chave, olhando também os padrões do messages.yml embutido: {@code getString(chave, padrão)} do Bukkit
     * ignora os padrões, e o messages.yml salvo no servidor numa versão antiga não tem as mensagens novas.
     */
    private String text(String key, String fallback) {
        String value = yaml.getString(key);
        return value == null ? fallback : value;
    }

    public List<String> list(String key) {
        return yaml.getStringList(key);
    }

    public boolean has(String key) {
        return yaml.contains(key);
    }

    public Component get(String key, String... placeholders) {
        return Text.parse(raw(key), placeholders);
    }

    public void send(Audience to, String key, String... placeholders) {
        String text = raw(key);
        if (text.isEmpty()) return;
        to.sendMessage(Text.parse(prefix + text, placeholders));
    }

    public void broadcast(Collection<? extends Audience> to, String key, String... placeholders) {
        String text = raw(key);
        if (text.isEmpty()) return;
        Component c = Text.parse(prefix + text, placeholders);
        to.forEach(a -> a.sendMessage(c));
    }

    /** Título {@code <key>.title} / {@code <key>.subtitle}. */
    public void title(Audience to, String key, int fadeIn, int stay, int fadeOut, String... placeholders) {
        Title t = Title.title(Text.parse(text(key + ".title", ""), placeholders),
                Text.parse(text(key + ".subtitle", ""), placeholders),
                Title.Times.times(Duration.ofMillis(fadeIn * 50L), Duration.ofMillis(stay * 50L), Duration.ofMillis(fadeOut * 50L)));
        to.showTitle(t);
    }

    public void actionBar(Audience to, String key, String... placeholders) {
        to.sendActionBar(get(key, placeholders));
    }
}
