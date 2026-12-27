package dev.monsterstrophies;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;

/** Remaining fixed positions of the original map. */
public final class Layout {

    public static final Pos LOBBY = new Pos(1046, 201, -639);
    public static final Pos SPECTATE = new Pos(1046, 165, -640);
    public static final Pos TOWER = new Pos(1046, 155, -640);
    public static final Pos GUARDIAN = new Pos(1046, 158, -640);
    public static final Pos BONUS_CHEST = new Pos(1047, 126, -640);
    public static final Pos TOWER_LEVEL_SIGN = new Pos(1043, 123, -640);
    public static final List<Pos> SHOP_CHESTS = List.of(new Pos(1018, 71, -674), new Pos(1087, 71, -674),
        new Pos(1018, 71, -605), new Pos(1075, 71, -605), new Pos(1049, 107, -625), new Pos(1050, 107, -625));
    /** The people behind the original map, on the wall of its lobby. */
    public record Credit(String name, double x, double y, double z) {}

    public static final List<Credit> CREDITS = List.of(
        new Credit("Mlakuss", 1041.5, 202.5, -645.5),
        new Credit("Neiko", 1042.5, 201.5, -645.5),
        new Credit("Exymat", 1043.5, 202.5, -645.5),
        new Credit("The_MurmeX", 1044.5, 201.5, -645.5),
        new Credit("Jbip", 1045.5, 202.5, -645.5),
        new Credit("EncestralZ", 1046.5, 201.5, -645.5),
        new Credit("FloxHunt", 1047.5, 202.5, -645.5),
        new Credit("Foleros", 1048.5, 201.5, -645.5),
        new Credit("Scynox", 1049.5, 202.5, -645.5),
        new Credit("DracoctiX", 1050.5, 201.5, -645.5),
        new Credit("Crorax", 1051.5, 202.5, -645.5),
        new Credit("Chlorophylle_", 1052.5, 201.5, -645.5),
        new Credit("GreenLenux", 1042.5, 202.5, -632.5),
        new Credit("Skywebz", 1045.5, 202.5, -632.5),
        new Credit("WindiePanda", 1048.5, 202.5, -632.5),
        new Credit("Zennel", 1051.5, 202.5, -632.5));

    public enum PadType { LEAP, SUPER_LEAP, LIGHT_LEAP, GLIDE }

    public static final Map<Pos, PadType> PADS = new HashMap<>();

    public enum OreType {
        LAPIS(Material.LAPIS_ORE, Material.DEEPSLATE_LAPIS_ORE, Material.LAPIS_LAZULI, 60),
        EMERALD(Material.EMERALD_ORE, Material.DEEPSLATE_EMERALD_ORE, Material.EMERALD, 120),
        DIAMOND(Material.DIAMOND_ORE, Material.DEEPSLATE_DIAMOND_ORE, Material.DIAMOND, 180);

        public final Material ore;
        public final Material deepOre;
        public final Material drop;
        public final int respawnSeconds;

        OreType(Material ore, Material deepOre, Material drop, int respawnSeconds) {
            this.ore = ore;
            this.deepOre = deepOre;
            this.drop = drop;
            this.respawnSeconds = respawnSeconds;
        }
    }

    public record Ore(Pos pos, OreType type, Monster owner) {
        public Material material() {
            return owner == Monster.BLAZE ? type.deepOre : type.ore;
        }
    }

    public static final List<Ore> ORES = new ArrayList<>();
    public static final Map<Pos, ShopItem> SHOP_SIGNS = new HashMap<>();

    static {
        for (int x = 1046; x <= 1047; x++) for (int z = -640; z <= -639; z++) PADS.put(new Pos(x, 89, z), PadType.SUPER_LEAP);
        PADS.put(new Pos(976, 64, -543), PadType.SUPER_LEAP);
        PADS.put(new Pos(1004, 91, -737), PadType.LEAP);
        PADS.put(new Pos(1144, 89, -613), PadType.LEAP);
        for (Pos p : List.of(new Pos(1014, 82, -660), new Pos(1016, 82, -619), new Pos(1083, 82, -619), new Pos(1085, 82, -660)))
            PADS.put(p, PadType.LIGHT_LEAP);
        for (Pos p : List.of(new Pos(1025, 124, -635), new Pos(1025, 124, -634), new Pos(1069, 124, -637), new Pos(1069, 124, -636)))
            PADS.put(p, PadType.GLIDE);

        ores(Monster.SLIME, OreType.DIAMOND, 966, 81, -674, 967, 76, -666, 969, 74, -662);
        ores(Monster.SLIME, OreType.EMERALD, 968, 81, -668, 968, 76, -659, 969, 75, -672);
        ores(Monster.SLIME, OreType.LAPIS, 967, 75, -673, 968, 76, -665, 970, 78, -671, 970, 77, -668, 970, 80, -660);
        ores(Monster.BLAZE, OreType.DIAMOND, 981, 63, -544, 986, 83, -550, 1001, 76, -546);
        ores(Monster.BLAZE, OreType.EMERALD, 995, 77, -560, 996, 76, -527, 1031, 74, -532);
        ores(Monster.BLAZE, OreType.LAPIS, 978, 77, -550, 985, 69, -549, 998, 72, -557, 1016, 77, -528, 1031, 76, -545);
        ores(Monster.ENDERMAN, OreType.DIAMOND, 1133, 76, -670, 1134, 68, -677, 1138, 66, -677);
        ores(Monster.ENDERMAN, OreType.EMERALD, 1132, 61, -680, 1135, 79, -676, 1136, 82, -676);
        ores(Monster.ENDERMAN, OreType.LAPIS, 1132, 68, -681, 1133, 75, -676, 1134, 71, -672, 1136, 70, -677, 1142, 75, -681);
        ores(Monster.CAVE_SPIDER, OreType.DIAMOND, 1065, 89, -545, 1071, 92, -535, 1080, 83, -528);
        ores(Monster.CAVE_SPIDER, OreType.EMERALD, 1072, 85, -553, 1076, 91, -545, 1080, 89, -546);
        ores(Monster.CAVE_SPIDER, OreType.LAPIS, 1063, 89, -547, 1072, 86, -547, 1076, 84, -550, 1080, 89, -554, 1087, 92, -547);

        // Armour wall: golden, iron, diamond. Weapon wall: pickaxes, bows, swords.
        walls(1011, 1, -685, 1011, 1, -663);
        walls(1080, 1, -685, 1080, 1, -663);
        walls(1013, -1, -594, 1013, -1, -616);
        walls(1082, -1, -594, 1082, -1, -616);
        stand(1023, -674, -675, -673, ShopItem.SPIDER_LEGS, ShopItem.SPIDER_POISON);
        stand(1092, -674, -675, -673, ShopItem.FLAMING_ROD, ShopItem.FLAMING_WALL);
        stand(1023, -605, -606, -604, ShopItem.DRAGON_STAFF, ShopItem.DRAGON_CHEER);
        stand(1070, -605, -604, -606, ShopItem.STICKY_BALL, ShopItem.STICKY_POTION);
        SHOP_SIGNS.put(TOWER_LEVEL_SIGN, ShopItem.LEVEL);
    }

    private static void ores(Monster owner, OreType type, int... c) {
        for (int i = 0; i < c.length; i += 3) ORES.add(new Ore(new Pos(c[i], c[i + 1], c[i + 2]), type, owner));
    }

    private static void walls(int ax, int adx, int az, int wx, int wdx, int wz) {
        ShopItem[][] armour = {
            {ShopItem.GOLDEN_BOOTS, ShopItem.IRON_BOOTS, ShopItem.DIAMOND_BOOTS},
            {ShopItem.GOLDEN_LEGGINGS, ShopItem.IRON_LEGGINGS, ShopItem.DIAMOND_LEGGINGS},
            {ShopItem.GOLDEN_CHESTPLATE, ShopItem.IRON_CHESTPLATE, ShopItem.DIAMOND_CHESTPLATE}};
        ShopItem[][] weapons = {
            {ShopItem.GOLDEN_PICKAXE, ShopItem.ARROW, ShopItem.GOLDEN_SWORD},
            {ShopItem.IRON_PICKAXE, ShopItem.BOW, ShopItem.IRON_SWORD},
            {ShopItem.DIAMOND_PICKAXE, ShopItem.INFINITY_BOW, ShopItem.DIAMOND_SWORD}};
        for (int row = 0; row < 3; row++) for (int col = 0; col < 3; col++) {
            SHOP_SIGNS.put(new Pos(ax + adx * col, 73 + row, az), armour[row][col]);
            SHOP_SIGNS.put(new Pos(wx + wdx * col, 73 + row, wz), weapons[row][col]);
        }
    }

    private static void stand(int x, int z, int permanentZ, int consumableZ, ShopItem permanent, ShopItem consumable) {
        SHOP_SIGNS.put(new Pos(x, 75, z), ShopItem.BOOKSHELF);
        SHOP_SIGNS.put(new Pos(x, 74, z), ShopItem.BEHEADER);
        SHOP_SIGNS.put(new Pos(x, 73, z), ShopItem.BRIDGE);
        SHOP_SIGNS.put(new Pos(x, 74, permanentZ), permanent);
        SHOP_SIGNS.put(new Pos(x, 74, consumableZ), consumable);
    }

    /** The chest in the team's own shop. */
    static Pos chest(Monster m) {
        return SHOP_CHESTS.stream().filter(c -> c.y() == m.shop.y() && c.z() == m.shop.z()).min(java.util.Comparator.comparingInt(c -> Math.abs(c.x() - m.shop.x()))).orElseThrow();
    }

    /** Places nobody may block with bridge blocks: ways in and out, pedestals, pads and the whole tower. */
    static boolean keepFree(Pos p) {
        if (p.y() >= 95 && Math.hypot(p.x() - TOWER.x(), p.z() - TOWER.z()) < 60) return true;
        for (Pos pad : PADS.keySet()) if (close(p, pad, 3) && p.y() >= pad.y() - 1 && p.y() < pad.y() + 12) return true;
        for (Monster m : Monster.values()) {
            if (close(p, m.base, 9) && Math.abs(p.y() - m.base.y()) < 12 || close(p, m.shop, 14) && p.y() < 80 && p.y() > 60) return true;
            for (Monster.Gate g : List.of(m.mine, m.arenaGate)) for (Pos spot : List.of(g.entrance(), g.inside(), g.backPlate(), g.backTarget()))
                if (close(p, spot, 4) && Math.abs(p.y() - spot.y()) < 7) return true;
        }
        return false;
    }

    private static boolean close(Pos a, Pos b, int range) {
        return Math.abs(a.x() - b.x()) <= range && Math.abs(a.z() - b.z()) <= range;
    }

    private Layout() {}
}
