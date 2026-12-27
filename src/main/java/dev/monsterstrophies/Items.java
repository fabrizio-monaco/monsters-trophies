package dev.monsterstrophies;

import com.destroystokyo.paper.profile.ProfileProperty;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.BlocksAttacks;
import io.papermc.paper.datacomponent.item.DyedItemColor;
import io.papermc.paper.datacomponent.item.ItemAdventurePredicate;
import io.papermc.paper.datacomponent.item.ItemArmorTrim;
import io.papermc.paper.datacomponent.item.ItemAttributeModifiers;
import io.papermc.paper.datacomponent.item.ItemEnchantments;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.datacomponent.item.PotionContents;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import io.papermc.paper.datacomponent.item.Tool;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import io.papermc.paper.datacomponent.item.UseEffects;
import io.papermc.paper.datacomponent.item.blocksattacks.DamageReduction;
import io.papermc.paper.block.BlockPredicate;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.set.RegistryKeySet;
import io.papermc.paper.registry.set.RegistrySet;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.util.TriState;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.BlockType;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemRarity;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Builds every item of the game from data components. */
public final class Items {

    public static final NamespacedKey ID = new NamespacedKey("monsterstrophies", "id");
    /** 1.8 terracotta hardness; real ores are tuned to be mined just as fast. */
    private static final float ORIGINAL_HARDNESS = 1.25f;

    private static final List<Material> ORES = List.of(Material.LAPIS_ORE, Material.EMERALD_ORE, Material.DIAMOND_ORE);
    private static final List<Material> DEEP_ORES = List.of(Material.DEEPSLATE_LAPIS_ORE, Material.DEEPSLATE_EMERALD_ORE, Material.DEEPSLATE_DIAMOND_ORE);
    private static final List<Material> BRIDGES = Arrays.stream(Monster.values()).map(m -> m.bridge).toList();
    /** Bookshelves may only be placed on these, around the shop's enchanting table. */
    public static final Material SHELF_SLOT = Material.SMOOTH_QUARTZ;

    public static String skinValue(Monster m) {
        String json = "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/" + m.skin + "\"}}}";
        return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }

    public static ResolvableProfile profile(Monster m) {
        return ResolvableProfile.resolvableProfile()
            .uuid(UUID.nameUUIDFromBytes(("monsterstrophies:" + m.id).getBytes(StandardCharsets.UTF_8)))
            .addProperty(new ProfileProperty("textures", skinValue(m))).build();
    }

    public static ItemStack head(Monster m) {
        ItemStack item = ItemStack.of(Material.PLAYER_HEAD);
        item.setData(DataComponentTypes.PROFILE, profile(m));
        return item;
    }

    /** What a team wears on its head. Monster heads are kept for trophies, so that nobody mistakes a player for a thief. */
    public static ItemStack mask(Monster m) {
        return tag(ItemStack.of(switch (m) {
            case SLIME -> Material.SLIME_BLOCK;
            case CAVE_SPIDER -> Material.BLUE_ICE;
            case BLAZE -> Material.MAGMA_BLOCK;
            case ENDERMAN -> Material.CRYING_OBSIDIAN;
        }), "helmet");
    }

    public static ItemStack trophy(Player p, Monster m) {
        ItemStack item = head(m);
        name(p, item, Msg.t("trophy.name", Msg.arg("monster", m.title())).color(m.color));
        lore(p, item, Msg.t("trophy.lore"));
        item.setData(DataComponentTypes.MAX_STACK_SIZE, 1);
        item.setData(DataComponentTypes.RARITY, ItemRarity.EPIC);
        item.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        item.unsetData(DataComponentTypes.EQUIPPABLE);
        return tag(item, "trophy:" + m.id);
    }

    public static List<ItemStack> starterArmour(Player p, Monster m) {
        List<ItemStack> armour = new ArrayList<>(List.of(name(p, mask(m), m.title())));
        for (Material type : List.of(Material.LEATHER_CHESTPLATE, Material.LEATHER_LEGGINGS, Material.LEATHER_BOOTS)) {
            ItemStack item = ItemStack.of(type);
            item.setData(DataComponentTypes.DYED_COLOR, DyedItemColor.dyedItemColor(m.leather));
            item.setData(DataComponentTypes.UNBREAKABLE);
            TrimMaterial material = switch (m) {
                case SLIME -> TrimMaterial.EMERALD;
                case CAVE_SPIDER -> TrimMaterial.REDSTONE;
                case BLAZE -> TrimMaterial.GOLD;
                case ENDERMAN -> TrimMaterial.AMETHYST;
            };
            TrimPattern pattern = switch (m) {
                case SLIME -> TrimPattern.TIDE;
                case CAVE_SPIDER -> TrimPattern.EYE;
                case BLAZE -> TrimPattern.RIB;
                case ENDERMAN -> TrimPattern.SPIRE;
            };
            item.setData(DataComponentTypes.TRIM, ItemArmorTrim.itemArmorTrim(new ArmorTrim(material, pattern)).build());
            hide(item);
            armour.add(item);
        }
        return armour;
    }

    public static ItemStack starterSword(Player p, Monster m) {
        ItemStack item = sword(ItemStack.of(Material.STONE_SWORD), 5);
        item.setData(DataComponentTypes.UNBREAKABLE);
        return name(p, item, Msg.t("item.basic_sword").color(m.color));
    }

    public static ItemStack starterPickaxe(Player p, Monster m) {
        ItemStack item = pickaxe(ItemStack.of(Material.STONE_PICKAXE), 3, 4, 0, false);
        item.setData(DataComponentTypes.UNBREAKABLE);
        return name(p, item, Msg.t("item.basic_pickaxe").color(m.color));
    }

    /** Creates a shop item for the given player, named in their language. */
    public static ItemStack shop(Player p, Monster team, ShopItem type) {
        ItemStack item = ItemStack.of(type.material);
        switch (type) {
            case GOLDEN_BOOTS -> enchant(item, Enchantment.FEATHER_FALLING, 5);
            case GOLDEN_LEGGINGS -> enchant(item, Enchantment.THORNS, 2);
            case GOLDEN_CHESTPLATE -> item.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.itemAttributes()
                .addModifier(Attribute.ARMOR, modifier("gold_armor", 5, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.CHEST), EquipmentSlotGroup.CHEST)
                .addModifier(Attribute.MAX_HEALTH, modifier("gold_health", 6, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.CHEST), EquipmentSlotGroup.CHEST).build());
            case IRON_SWORD -> sword(item, 6);
            case GOLDEN_SWORD -> enchant(sword(item, 4), Enchantment.SHARPNESS, 3);
            case DIAMOND_SWORD -> sword(item, 7);
            case INFINITY_BOW -> enchant(item, Enchantment.INFINITY, 1);
            case IRON_PICKAXE -> enchant(pickaxe(item, 4, 6, 0, false), Enchantment.UNBREAKING, 2);
            case GOLDEN_PICKAXE -> enchant(pickaxe(item, 2, 12, 10, false), Enchantment.EFFICIENCY, 3);
            case DIAMOND_PICKAXE -> pickaxe(item, 5, 8, 0, true);
            case BOOKSHELF -> item.setData(DataComponentTypes.CAN_PLACE_ON, predicate(List.of(SHELF_SLOT)));
            case BRIDGE -> {
                item = ItemStack.of(team.bridge, 8);
                List<Material> on = new ArrayList<>(BRIDGES);
                on.add(Material.LAPIS_BLOCK);
                item.setData(DataComponentTypes.CAN_PLACE_ON, predicate(on));
            }
            case BEHEADER -> {
                item.setData(DataComponentTypes.CAN_BREAK, predicate(List.of(Material.PLAYER_HEAD)));
                item.setData(DataComponentTypes.MAX_DAMAGE, 1);
                item.setData(DataComponentTypes.RARITY, ItemRarity.EPIC);
                item.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
                melee(item, 6);
            }
            case STICKY_BALL -> {
                enchant(item, Enchantment.SHARPNESS, 2);
                attribute(item, Attribute.KNOCKBACK_RESISTANCE, 0.6, AttributeModifier.Operation.ADD_NUMBER);
            }
            case SPIDER_LEGS -> {
                item.unsetData(DataComponentTypes.FOOD);
                item.unsetData(DataComponentTypes.CONSUMABLE);
                enchant(item, Enchantment.SHARPNESS, 2);
                attribute(item, Attribute.MOVEMENT_SPEED, 0.3, AttributeModifier.Operation.MULTIPLY_SCALAR_1);
            }
            case FLAMING_ROD -> enchant(item, Enchantment.FIRE_ASPECT, 3);
            case DRAGON_STAFF -> enchant(item, Enchantment.KNOCKBACK, 2);
            case STICKY_POTION -> potion(item, team, effect(PotionEffectType.SLOWNESS, 6, 6), effect(PotionEffectType.WEAKNESS, 6, 6), effect(PotionEffectType.RESISTANCE, 6, 4));
            case SPIDER_POISON -> potion(item, team, effect(PotionEffectType.POISON, 10, 1));
            case FLAMING_WALL -> potion(item, team, effect(PotionEffectType.RESISTANCE, 20, 1), effect(PotionEffectType.FIRE_RESISTANCE, 20, 0));
            case DRAGON_CHEER -> potion(item, team, effect(PotionEffectType.STRENGTH, 15, 1));
            default -> { }
        }
        if (type.only != null || type == ShopItem.BEHEADER) {
            name(p, item, Msg.t("item." + type.id()).color(type.only == null ? NamedTextColor.RED : type.only.color));
        } else if (type == ShopItem.BRIDGE || type == ShopItem.INFINITY_BOW || type == ShopItem.RESCUE_FEATHER) {
            name(p, item, Msg.t("item." + type.id()).color(NamedTextColor.WHITE));
        }
        if (type.category == ShopItem.Category.RAID) lore(p, item, Msg.t("item." + type.id() + ".lore"));
        return tag(item, type.id());
    }

    /** A team potion for computer players, with the same effects as the one in the shop. */
    static ItemStack brew(ShopItem type, Monster team) {
        ItemStack item = ItemStack.of(type.material);
        if (type == ShopItem.STICKY_POTION) potion(item, team, effect(PotionEffectType.SLOWNESS, 6, 6), effect(PotionEffectType.WEAKNESS, 6, 6), effect(PotionEffectType.RESISTANCE, 6, 4));
        else potion(item, team, effect(PotionEffectType.POISON, 10, 1));
        return tag(item, type.id());
    }

    // ---- building blocks -------------------------------------------------------------------

    public static ItemStack name(Player p, ItemStack item, Component name) {
        item.setData(DataComponentTypes.CUSTOM_NAME, Msg.render(p, Msg.plain(name)));
        return item;
    }

    public static ItemStack lore(Player p, ItemStack item, Component... lines) {
        ItemLore.Builder lore = ItemLore.lore();
        for (Component line : lines) lore.addLine(Msg.render(p, Msg.plain(line.colorIfAbsent(NamedTextColor.GRAY))));
        item.setData(DataComponentTypes.LORE, lore.build());
        return item;
    }

    public static ItemStack tag(ItemStack item, String id) {
        item.editPersistentDataContainer(data -> data.set(ID, PersistentDataType.STRING, id));
        return item;
    }

    public static String id(ItemStack item) {
        return item == null || item.isEmpty() ? "" : item.getPersistentDataContainer().getOrDefault(ID, PersistentDataType.STRING, "");
    }

    /** The monster if the item is a stolen trophy, otherwise null. */
    public static Monster trophyOf(ItemStack item) {
        String id = id(item);
        return id.startsWith("trophy:") ? Monster.byId(id.substring(7)) : null;
    }

    private static void hide(ItemStack item) {
        item.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay()
            .addHiddenComponents(DataComponentTypes.TRIM, DataComponentTypes.DYED_COLOR, DataComponentTypes.UNBREAKABLE).build());
    }

    private static ItemStack enchant(ItemStack item, Enchantment enchantment, int level) {
        item.setData(DataComponentTypes.ENCHANTMENTS, ItemEnchantments.itemEnchantments(Map.of(enchantment, level)));
        return item;
    }

    private static AttributeModifier modifier(String key, double amount, AttributeModifier.Operation op, EquipmentSlotGroup slot) {
        return new AttributeModifier(new NamespacedKey("monsterstrophies", key), amount, op, slot);
    }

    private static void attribute(ItemStack item, Attribute attribute, double amount, AttributeModifier.Operation op) {
        item.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.itemAttributes()
            .addModifier(attribute, modifier("held_" + attribute.getKey().value(), amount, op, EquipmentSlotGroup.MAINHAND), EquipmentSlotGroup.MAINHAND).build());
    }

    private static ItemStack melee(ItemStack item, double bonus) {
        attribute(item, Attribute.ATTACK_DAMAGE, bonus, AttributeModifier.Operation.ADD_NUMBER);
        return item;
    }

    /** 1.8 damage plus right-click blocking, which halves the damage taken. */
    private static ItemStack sword(ItemStack item, double bonus) {
        melee(item, bonus);
        item.setData(DataComponentTypes.BLOCKS_ATTACKS, BlocksAttacks.blocksAttacks().blockDelaySeconds(0).disableCooldownScale(0)
            .addDamageReduction(DamageReduction.damageReduction().horizontalBlockingAngle(360).base(0).factor(0.5f).build()).build());
        item.setData(DataComponentTypes.USE_EFFECTS, UseEffects.useEffects().canSprint(false).speedMultiplier(0.35f).build());
        return item;
    }

    /**
     * @param speed original tool speed
     * @param efficiency bonus the enchantment adds afterwards, which must be scaled as well
     */
    private static ItemStack pickaxe(ItemStack item, double bonus, float speed, float efficiency, boolean bridges) {
        melee(item, bonus);
        List<Material> breakable = new ArrayList<>(ORES);
        breakable.addAll(DEEP_ORES);
        Tool.Builder tool = Tool.tool().damagePerBlock(1).defaultMiningSpeed(1)
            .addRule(rule(ORES, speed, efficiency, 3f, ORIGINAL_HARDNESS))
            .addRule(rule(DEEP_ORES, speed, efficiency, 4.5f, ORIGINAL_HARDNESS));
        if (bridges) {
            breakable.addAll(BRIDGES);
            tool.addRule(rule(BRIDGES, speed, efficiency, 1.8f, 0.8f));
        }
        item.setData(DataComponentTypes.TOOL, tool.build());
        item.setData(DataComponentTypes.CAN_BREAK, predicate(breakable));
        return item;
    }

    private static Tool.Rule rule(List<Material> blocks, float speed, float bonus, float hardness, float original) {
        float scaled = (speed + bonus) * hardness / original - bonus;
        return Tool.rule(keys(blocks), scaled, TriState.TRUE);
    }

    private static void potion(ItemStack item, Monster team, PotionEffect... effects) {
        item.setData(DataComponentTypes.POTION_CONTENTS, PotionContents.potionContents()
            .customColor(team == null ? Color.WHITE : team.bukkitColor()).addCustomEffects(List.of(effects)).build());
    }

    private static PotionEffect effect(PotionEffectType type, int seconds, int amplifier) {
        return new PotionEffect(type, seconds * 20, amplifier);
    }

    private static ItemAdventurePredicate predicate(List<Material> blocks) {
        return ItemAdventurePredicate.itemAdventurePredicate(List.of(BlockPredicate.predicate().blocks(keys(blocks)).build()));
    }

    private static RegistryKeySet<BlockType> keys(List<Material> blocks) {
        return RegistrySet.keySetFromValues(RegistryKey.BLOCK, blocks.stream().map(Material::asBlockType).toList());
    }

    private Items() {}
}
