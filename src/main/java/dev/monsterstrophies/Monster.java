package dev.monsterstrophies;

import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.Material;

/** The four teams, with the positions the original map wired into its command blocks. */
public enum Monster {
    SLIME("slime", 0x7DE86B, NamedTextColor.GREEN, 0x6CC24A, Material.LIME_CONCRETE, Material.VERDANT_FROGLIGHT,
        "16ad20fc2d579be250d3db659c832da2b478a73a698b7ea10d18c9162e4d9b5",
        new Pos(1043, 155, -643), 6,
        new Pos(1081, 82, -605), 135, new Pos(1079, 81, -607), new Pos(1086, 71, -605), 90, new Pos(1092, 73, -605),
        new Gate(new Pos(995, 82, -674), new Pos(966, 83, -669), new Pos(969, 87, -661), new Pos(995, 87, -674)),
        new Gate(new Pos(1012, 82, -691), new Pos(1013, 87, -729), new Pos(998, 85, -733), new Pos(1012, 87, -691)),
        new Arena(new Pos(1012, 86, -733), List.of(new Pos(1016, 85, -722), new Pos(1016, 87, -733)),
            new Pos(1000, 85, -736), new Pos(1013, 89, -720), new Pos(1023, 93, -730))),
    CAVE_SPIDER("cave_spider", 0x4FA3FF, NamedTextColor.BLUE, 0x1633B7, Material.BLUE_CONCRETE, Material.CHISELED_DEEPSLATE,
        "41645dfd77d09923107b3496e94eeb5c30329f97efc96ed76e226e98224",
        new Pos(1050, 155, -636), 14,
        new Pos(1012, 82, -674), 315, new Pos(1014, 81, -672), new Pos(1007, 71, -674), 270, new Pos(1001, 73, -674),
        new Gate(new Pos(1081, 82, -588), new Pos(1077, 86, -553), new Pos(1065, 91, -553), new Pos(1081, 87, -588)),
        new Gate(new Pos(1098, 82, -605), new Pos(1140, 86, -609), new Pos(1159, 94, -622), new Pos(1098, 87, -605)),
        new Arena(new Pos(1141, 87, -612), List.of(new Pos(1139, 86, -608), new Pos(1128, 82, -600)),
            new Pos(1140, 84, -597), new Pos(1132, 84, -609), new Pos(1155, 94, -618))),
    BLAZE("blaze", 0xFFB02E, NamedTextColor.GOLD, 0xD49D3F, Material.ORANGE_CONCRETE, Material.SHROOMLIGHT,
        "b78ef2e4cf2c41a2d14bfde9caff10219f5b1bf5b35a49eb51c6467882cb5f0",
        new Pos(1043, 155, -636), 2,
        new Pos(1081, 82, -674), 45, new Pos(1079, 81, -672), new Pos(1076, 71, -674), 270, new Pos(1070, 73, -674),
        new Gate(new Pos(1012, 82, -588), new Pos(1011, 78, -545), new Pos(1024, 77, -546), new Pos(1012, 87, -588)),
        new Gate(new Pos(995, 82, -605), new Pos(973, 80, -590), new Pos(950, 80, -598), new Pos(995, 87, -605)),
        new Arena(new Pos(964, 80, -593), List.of(new Pos(971, 83, -584), new Pos(972, 77, -600)),
            new Pos(965, 88, -593), new Pos(958, 82, -598), new Pos(962, 75, -591))),
    ENDERMAN("enderman", 0xC77DFF, NamedTextColor.DARK_PURPLE, 0x1C1C2C, Material.PURPLE_CONCRETE, Material.CRYING_OBSIDIAN,
        "7a59bb0a7a32965b3d90d8eafa899d1835f424509eadd4e6b709ada50b9cf",
        new Pos(1050, 155, -643), 10,
        new Pos(1012, 82, -605), 225, new Pos(1014, 81, -607), new Pos(1007, 71, -605), 270, new Pos(1001, 73, -605),
        new Gate(new Pos(1099, 82, -674), new Pos(1133, 79, -686), new Pos(1134, 85, -676), new Pos(1099, 87, -674)),
        new Gate(new Pos(1081, 82, -691), new Pos(1095, 81, -737), new Pos(1076, 85, -755), new Pos(1081, 87, -691)),
        new Arena(new Pos(1089, 81, -745), List.of(new Pos(1092, 90, -749), new Pos(1068, 79, -754)),
            new Pos(1087, 90, -746), new Pos(1104, 86, -740), new Pos(1104, 80, -749)));

    /** A one-way portal into a private area and the plate that leads back out. */
    public record Gate(Pos entrance, Pos inside, Pos backPlate, Pos backTarget) {}

    public record Arena(Pos center, List<Pos> zombies, Pos skeleton, Pos piglin, Pos witch) {}

    public final String id;
    public final TextColor color;
    public final NamedTextColor teamColor;
    public final Color leather;
    public final Material bridge;
    public final Material pedestal;
    public final String skin;
    public final Pos trophy;
    public final int trophyRotation;
    public final Pos base;
    public final float baseYaw;
    public final Pos shopPad;
    public final Pos shop;
    public final float shopYaw;
    public final Pos shopExit;
    public final Gate mine;
    public final Gate arenaGate;
    public final Arena arena;

    Monster(String id, int color, NamedTextColor teamColor, int leather, Material bridge, Material pedestal, String skin,
            Pos trophy, int trophyRotation, Pos base, float baseYaw, Pos shopPad, Pos shop, float shopYaw, Pos shopExit,
            Gate mine, Gate arenaGate, Arena arena) {
        this.id = id;
        this.color = TextColor.color(color);
        this.teamColor = teamColor;
        this.leather = Color.fromRGB(leather);
        this.bridge = bridge;
        this.pedestal = pedestal;
        this.skin = skin;
        this.trophy = trophy;
        this.trophyRotation = trophyRotation;
        this.base = base;
        this.baseYaw = baseYaw;
        this.shopPad = shopPad;
        this.shop = shop;
        this.shopYaw = shopYaw;
        this.shopExit = shopExit;
        this.mine = mine;
        this.arenaGate = arenaGate;
        this.arena = arena;
    }

    /** Where this team has to place each opposing trophy (the pedestal block itself). */
    public Map<Monster, Pos> pedestals() {
        return switch (this) {
            case SLIME -> Map.of(ENDERMAN, new Pos(1079, 82, -603), CAVE_SPIDER, new Pos(1083, 82, -603), BLAZE, new Pos(1083, 82, -607));
            case CAVE_SPIDER -> Map.of(BLAZE, new Pos(1014, 82, -676), SLIME, new Pos(1010, 82, -676), ENDERMAN, new Pos(1010, 82, -672));
            case BLAZE -> Map.of(SLIME, new Pos(1083, 82, -672), ENDERMAN, new Pos(1083, 82, -676), CAVE_SPIDER, new Pos(1079, 82, -676));
            case ENDERMAN -> Map.of(CAVE_SPIDER, new Pos(1010, 82, -607), BLAZE, new Pos(1010, 82, -603), SLIME, new Pos(1014, 82, -603));
        };
    }

    public Color bukkitColor() {
        return Color.fromRGB(color.value());
    }

    /** Team name in team colour, e.g. "Slimes". */
    public Component team() {
        return Msg.t("team." + id).color(color);
    }

    /** Single monster name in team colour, e.g. "Slime". */
    public Component title() {
        return Msg.t("monster." + id).color(color);
    }

    /** Its trophy in team colour, e.g. "Slime Trophy". */
    public Component prize() {
        return Msg.t("trophy." + id).color(color);
    }

    public static Monster byId(String id) {
        for (Monster m : values()) if (m.id.equalsIgnoreCase(id)) return m;
        return null;
    }
}
