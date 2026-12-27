package dev.monsterstrophies;

import static org.junit.jupiter.api.Assertions.*;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.translation.GlobalTranslator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class LayoutTest {

    @BeforeAll
    static void load() {
        Msg.load();
    }

    @Test
    void everyTeamHasThreeOpposingPedestalsAtItsOwnBase() {
        Set<Pos> seen = new HashSet<>();
        for (Monster m : Monster.values()) {
            assertEquals(EnumSet.complementOf(EnumSet.of(m)), m.pedestals().keySet());
            m.pedestals().values().forEach(p -> {
                assertTrue(seen.add(p));
                assertTrue(Math.abs(p.x() - m.base.x()) == 2 && Math.abs(p.z() - m.base.z()) == 2, m + " " + p);
            });
        }
    }

    @Test
    void everyTeamHasElevenOres() {
        assertEquals(44, Layout.ORES.stream().map(Layout.Ore::pos).distinct().count());
        for (Monster m : Monster.values()) for (Layout.OreType t : Layout.OreType.values())
            assertEquals(t == Layout.OreType.LAPIS ? 5 : 3, Layout.ORES.stream().filter(o -> o.owner() == m && o.type() == t).count());
    }

    @Test
    void shopSignsCoverEveryItem() {
        assertEquals(4 * 23 + 1, Layout.SHOP_SIGNS.size());
        assertEquals(EnumSet.complementOf(EnumSet.of(ShopItem.RESCUE_FEATHER)), EnumSet.copyOf(Layout.SHOP_SIGNS.values()));
    }

    @Test
    void languagesHaveTheSameKeysAndPlaceholders() {
        var en = Msg.read("en");
        var de = Msg.read("de");
        assertEquals(en.keySet(), de.keySet());
        Pattern tag = Pattern.compile("<([a-z_]+)>");
        en.forEach((k, v) -> assertEquals(tag.matcher(v).results().map(r -> r.group(1)).collect(java.util.stream.Collectors.toSet()),
            tag.matcher(de.get(k)).results().map(r -> r.group(1)).collect(java.util.stream.Collectors.toSet()), k));
        for (ShopItem i : ShopItem.values()) assertTrue(en.containsKey("mt.item." + i.id()) && en.containsKey("mt.item." + i.id() + ".lore"), i.id());
    }

    @Test
    void nestedTranslationsResolve() {
        Component c = GlobalTranslator.render(Msg.t("trophy.ours", Msg.arg("trophy", Monster.SLIME.prize())), Locale.GERMANY);
        assertEquals("Euer Team hat die Schleim-Trophäe! Bringt sie heim", PlainTextComponentSerializer.plainText().serialize(c));
    }
}
