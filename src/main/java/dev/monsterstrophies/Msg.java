package dev.monsterstrophies;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.minimessage.translation.Argument;
import net.kyori.adventure.text.minimessage.translation.MiniMessageTranslationStore;
import net.kyori.adventure.text.object.ObjectContents;
import net.kyori.adventure.text.object.PlayerHeadObjectContents;
import net.kyori.adventure.translation.GlobalTranslator;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Texts: every string is a translation key, resolved in each player's own language. */
public final class Msg {

    private static final MiniMessageTranslationStore STORE = MiniMessageTranslationStore.create(Key.key("monsterstrophies", "lang"));

    public static void load() {
        STORE.defaultLocale(Locale.ENGLISH);
        for (Locale locale : new Locale[] {Locale.ENGLISH, Locale.GERMAN}) STORE.registerAll(locale, read(locale.getLanguage()));
        GlobalTranslator.translator().addSource(STORE);
    }

    public static void unload() {
        GlobalTranslator.translator().removeSource(STORE);
    }

    static Map<String, String> read(String language) {
        Properties properties = new Properties();
        try (Reader in = new InputStreamReader(Msg.class.getResourceAsStream("/lang/" + language + ".properties"), StandardCharsets.UTF_8)) {
            properties.load(in);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read language " + language, e);
        }
        Map<String, String> map = new HashMap<>();
        properties.forEach((k, v) -> map.put("mt." + k, (String) v));
        return map;
    }

    public static Component t(String key, ComponentLike... args) {
        return Component.translatable("mt." + key, args);
    }

    public static ComponentLike arg(String name, ComponentLike value) {
        return Argument.component(name, value);
    }

    public static ComponentLike arg(String name, Object value) {
        return Argument.string(name, String.valueOf(value));
    }

    /**
     * A text with a changing number, for places that are only updated when their text differs. Two translations that differ
     * only in {@link #arg(String, Object)} count as equal, so the value is also kept as an invisible marker.
     */
    public static Component live(String key, String name, Object value) {
        return t(key, arg(name, value)).insertion(String.valueOf(value));
    }

    /** Resolves translations now, for places that store the text (items, dialogs). */
    public static Component render(Player player, Component component) {
        return GlobalTranslator.render(component, player.locale());
    }

    /** Item text without the default italics. */
    public static Component plain(Component component) {
        return component.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    /** The monster's face as an inline icon. */
    public static Component face(Monster monster) {
        return Component.object(ObjectContents.playerHead()
            .profileProperty(PlayerHeadObjectContents.property("textures", Items.skinValue(monster))).build()).color(NamedTextColor.WHITE)
            .shadowColor(ShadowColor.none());
    }

    public static Component face(Player player) {
        return Component.object(ObjectContents.playerHead(player.getUniqueId())).color(NamedTextColor.WHITE);
    }

    /** An item texture as an inline icon. */
    public static Component icon(Material item) {
        String kind = item.isBlock() ? "block" : "item";
        return Component.object(ObjectContents.sprite(Key.key(kind + "s"), Key.key(kind + "/" + item.getKey().value()))).color(NamedTextColor.WHITE);
    }

    public static String clock(long seconds) {
        seconds = Math.max(0, seconds);
        return "%d:%02d".formatted(seconds / 60, seconds % 60);
    }

    private Msg() {}
}
