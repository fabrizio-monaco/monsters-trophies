package dev.monsterstrophies;

import java.util.Locale;
import org.bukkit.Material;

public enum ShopItem {
    GOLDEN_BOOTS(Category.ARMOUR, Currency.NUGGET, Material.GOLDEN_BOOTS),
    IRON_BOOTS(Category.ARMOUR, Currency.NUGGET, Material.IRON_BOOTS),
    DIAMOND_BOOTS(Category.ARMOUR, Currency.NUGGET, Material.DIAMOND_BOOTS),
    GOLDEN_LEGGINGS(Category.ARMOUR, Currency.NUGGET, Material.GOLDEN_LEGGINGS),
    IRON_LEGGINGS(Category.ARMOUR, Currency.NUGGET, Material.IRON_LEGGINGS),
    DIAMOND_LEGGINGS(Category.ARMOUR, Currency.NUGGET, Material.DIAMOND_LEGGINGS),
    GOLDEN_CHESTPLATE(Category.ARMOUR, Currency.NUGGET, Material.GOLDEN_CHESTPLATE),
    IRON_CHESTPLATE(Category.ARMOUR, Currency.NUGGET, Material.IRON_CHESTPLATE),
    DIAMOND_CHESTPLATE(Category.ARMOUR, Currency.NUGGET, Material.DIAMOND_CHESTPLATE),
    IRON_SWORD(Category.WEAPONS, Currency.NUGGET, Material.IRON_SWORD),
    GOLDEN_SWORD(Category.WEAPONS, Currency.NUGGET, Material.GOLDEN_SWORD),
    DIAMOND_SWORD(Category.WEAPONS, Currency.DIAMOND, Material.DIAMOND_SWORD),
    BOW(Category.WEAPONS, Currency.EMERALD, Material.BOW),
    INFINITY_BOW(Category.WEAPONS, Currency.DIAMOND, Material.BOW),
    ARROW(Category.WEAPONS, Currency.NUGGET, Material.ARROW),
    IRON_PICKAXE(Category.TOOLS, Currency.NUGGET, Material.IRON_PICKAXE),
    GOLDEN_PICKAXE(Category.TOOLS, Currency.NUGGET, Material.GOLDEN_PICKAXE),
    DIAMOND_PICKAXE(Category.TOOLS, Currency.DIAMOND, Material.DIAMOND_PICKAXE),
    BOOKSHELF(Category.TOOLS, Currency.LAPIS, Material.BOOKSHELF),
    BEHEADER(Category.RAID, Currency.DIAMOND, Material.DIAMOND_AXE),
    BRIDGE(Category.RAID, Currency.NUGGET, Material.LAPIS_BLOCK),
    /** Only sold by the merchant, there is no sign for it on the original map. */
    RESCUE_FEATHER(Category.RAID, Currency.NUGGET, Material.FEATHER),
    STICKY_BALL(Category.RAID, Currency.EMERALD, Material.SLIME_BALL, Monster.SLIME),
    STICKY_POTION(Category.RAID, Currency.EMERALD, Material.SPLASH_POTION, Monster.SLIME),
    SPIDER_LEGS(Category.RAID, Currency.EMERALD, Material.SPIDER_EYE, Monster.CAVE_SPIDER),
    SPIDER_POISON(Category.RAID, Currency.EMERALD, Material.SPLASH_POTION, Monster.CAVE_SPIDER),
    FLAMING_ROD(Category.RAID, Currency.EMERALD, Material.BLAZE_ROD, Monster.BLAZE),
    FLAMING_WALL(Category.RAID, Currency.EMERALD, Material.POTION, Monster.BLAZE),
    DRAGON_STAFF(Category.RAID, Currency.EMERALD, Material.STICK, Monster.ENDERMAN),
    DRAGON_CHEER(Category.RAID, Currency.EMERALD, Material.POTION, Monster.ENDERMAN),
    /** Only sold by the sign inside the tower. */
    LEVEL(null, Currency.LAPIS, Material.EXPERIENCE_BOTTLE);

    public enum Category {
        RAID(Material.DIAMOND_AXE), WEAPONS(Material.DIAMOND_SWORD), ARMOUR(Material.DIAMOND_CHESTPLATE), TOOLS(Material.DIAMOND_PICKAXE);

        public final Material icon;

        Category(Material icon) {
            this.icon = icon;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public enum Currency {
        NUGGET(Material.GOLD_NUGGET, 0xFFD84D), LAPIS(Material.LAPIS_LAZULI, 0x5B8CFF),
        EMERALD(Material.EMERALD, 0x3DDC84), DIAMOND(Material.DIAMOND, 0x6BE9F0);

        public final Material material;
        public final int color;

        Currency(Material material, int color) {
            this.material = material;
            this.color = color;
        }
    }

    public final Category category;
    public final Currency currency;
    public final Material material;
    /** Only this team can buy the item; null means everyone. */
    public final Monster only;

    ShopItem(Category category, Currency currency, Material material) {
        this(category, currency, material, null);
    }

    ShopItem(Category category, Currency currency, Material material, Monster only) {
        this.category = category;
        this.currency = currency;
        this.material = material;
        this.only = only;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
