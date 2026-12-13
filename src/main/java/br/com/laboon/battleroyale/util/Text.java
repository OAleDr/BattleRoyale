package br.com.laboon.battleroyale.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** MiniMessage com placeholders {@code <chave>} (valores sempre como texto, nunca interpretados). */
public final class Text {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private Text() {
    }

    public static Component parse(String text, String... placeholders) {
        if (text == null || text.isEmpty()) return Component.empty();
        return MM.deserialize(legacy(text), resolver(placeholders));
    }

    /** Para nomes e descrições de itens: sem o itálico padrão do Minecraft. */
    public static Component item(String text, String... placeholders) {
        return parse(text, placeholders).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    public static List<Component> items(List<String> lines, String... placeholders) {
        List<Component> out = new ArrayList<>();
        for (String l : lines) out.add(item(l, placeholders));
        return out;
    }

    public static TagResolver resolver(String... kv) {
        List<TagResolver> list = new ArrayList<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            String v = kv[i + 1] == null ? "" : kv[i + 1];
            list.add(v.startsWith(FORMATTED) ? Placeholder.parsed(kv[i], legacy(v.substring(FORMATTED.length())))
                    : Placeholder.unparsed(kv[i], v));
        }
        return TagResolver.resolver(list);
    }

    /** Marca de valor com cores (vem das mensagens do plugin); nomes de jogadores nunca começam com ela. */
    private static final String FORMATTED = "\u0001";

    /**
     * Valor de placeholder que mantém as cores ({@code <red>}...): só para textos das mensagens do plugin, nunca para
     * algo que o jogador digita.
     */
    public static String formatted(String messageText) {
        return FORMATTED + (messageText == null ? "" : messageText);
    }

    /** Aceita também códigos {@code &a} (como a API do Laboon). */
    static String legacy(String s) {
        if (s.indexOf('&') < 0) return s;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '&' && i + 1 < s.length()) {
                String tag = switch (Character.toLowerCase(s.charAt(i + 1))) {
                    case '0' -> "<black>"; case '1' -> "<dark_blue>"; case '2' -> "<dark_green>"; case '3' -> "<dark_aqua>";
                    case '4' -> "<dark_red>"; case '5' -> "<dark_purple>"; case '6' -> "<gold>"; case '7' -> "<gray>";
                    case '8' -> "<dark_gray>"; case '9' -> "<blue>"; case 'a' -> "<green>"; case 'b' -> "<aqua>";
                    case 'c' -> "<red>"; case 'd' -> "<light_purple>"; case 'e' -> "<yellow>"; case 'f' -> "<white>";
                    case 'l' -> "<bold>"; case 'o' -> "<italic>"; case 'n' -> "<underlined>"; case 'm' -> "<strikethrough>";
                    case 'r' -> "<reset>";
                    default -> null;
                };
                if (tag != null) {
                    out.append(tag);
                    i++;
                    continue;
                }
            }
            out.append(c);
        }
        return out.toString();
    }

    /** mm:ss */
    public static String clock(long seconds) {
        long s = Math.max(0, seconds);
        return String.format("%02d:%02d", s / 60, s % 60);
    }

    public static String clock(Duration d) {
        return clock(d.toSeconds());
    }
}
