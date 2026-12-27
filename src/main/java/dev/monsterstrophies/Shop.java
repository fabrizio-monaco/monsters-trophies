package dev.monsterstrophies;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Material;
import org.bukkit.block.Sign;
import org.bukkit.block.sign.Side;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Buying through the original wall signs or the shopkeeper's dialog. */
public final class Shop {

    public static int price(Game game, ShopItem item) {
        return game.plugin.getConfig().getInt("prices." + item.id(), 1);
    }

    public static int count(Player p, ShopItem.Currency currency) {
        int n = 0;
        for (ItemStack item : p.getInventory().getStorageContents()) if (item != null && item.getType() == currency.material) n += item.getAmount();
        return n;
    }

    public static Component priceTag(Game game, ShopItem item) {
        return Component.text(price(game, item) + " ", TextColor.color(item.currency.color)).append(Msg.icon(item.currency.material));
    }

    public static boolean buy(Game game, Player p, ShopItem type) {
        Fighter f = game.fighter(p);
        if (!game.running() || f == null) return false;
        if (type.only != null && type.only != f.team) {
            p.sendActionBar(Msg.t("shop.other_team", Msg.arg("team", type.only.team())));
            return false;
        }
        int price = price(game, type);
        int have = count(p, type.currency);
        if (have < price) {
            p.sendActionBar(Msg.t("shop.missing", Msg.arg("count", price - have), Msg.arg("icon", Msg.icon(type.currency.material))));
            Game.sound(p, "block.note_block.bass", 0.8f, 0.7f);
            return false;
        }
        p.getInventory().removeItem(ItemStack.of(type.currency.material, price));
        if (type == ShopItem.LEVEL) p.giveExpLevels(1);
        else Game.give(p, Items.shop(p, f.team, type));
        p.sendActionBar(Msg.t("shop.bought", Msg.arg("item", Msg.t("item." + type.id()))));
        Game.sound(p, "entity.villager.trade", 0.7f, 1.2f);
        Game.sound(p, "entity.experience_orb.pickup", 0.4f, 0.8f);
        return true;
    }

    public static void writeSigns(Game game) {
        Layout.SHOP_SIGNS.forEach((pos, item) -> {
            if (!(pos.block(game.world).getState() instanceof Sign sign)) {
                game.plugin.getLogger().warning("No shop sign at " + pos);
                return;
            }
            var side = sign.getSide(Side.FRONT);
            TextColor color = item == ShopItem.BEHEADER ? NamedTextColor.RED : item.only != null ? item.only.color : NamedTextColor.WHITE;
            side.line(0, item.material.isBlock() || item == ShopItem.LEVEL ? Component.empty() : Msg.icon(item.material));
            side.line(1, Msg.t("item." + item.id() + ".short").color(color));
            side.line(2, priceTag(game, item));
            side.line(3, Component.empty());
            side.setGlowingText(true);
            side.setColor(org.bukkit.DyeColor.BLACK);
            sign.setWaxed(true);
            sign.update(true, false);
        });
        easterEgg(game, new Pos(1043, 119, -629), "fillip");
        easterEgg(game, new Pos(1060, 124, -646), "bucket");
        easterEgg(game, new Pos(1048, 165, -660), "beheader");
    }

    /** The original's three hidden signs, each good for one player per match. */
    private static void easterEgg(Game game, Pos pos, String id) {
        var block = game.arena.change(pos);
        if (!(block.getState() instanceof Sign)) {
            org.bukkit.block.BlockFace face = null;
            for (org.bukkit.block.BlockFace f : List.of(org.bukkit.block.BlockFace.SOUTH, org.bukkit.block.BlockFace.NORTH, org.bukkit.block.BlockFace.EAST, org.bukkit.block.BlockFace.WEST))
                if (block.getRelative(f.getOppositeFace()).isSolid()) {
                    face = f;
                    break;
                }
            if (face == null) return;
            var data = (org.bukkit.block.data.type.WallSign) Material.OAK_WALL_SIGN.createBlockData();
            data.setFacing(face);
            block.setBlockData(data, false);
        }
        Sign sign = (Sign) block.getState();
        sign.getSide(Side.FRONT).line(1, Msg.t("egg." + id).color(NamedTextColor.DARK_RED));
        sign.getSide(Side.FRONT).line(2, Msg.t("egg.click"));
        sign.setWaxed(true);
        sign.update(true, false);
    }

    public static boolean claimEgg(Game game, Player p, Pos pos) {
        Fighter f = game.fighter(p);
        if (f == null) return false;
        ItemStack gift;
        if (pos.equals(new Pos(1043, 119, -629))) {
            gift = Items.name(p, ItemStack.of(Material.BOW), Msg.t("egg.fillip").color(NamedTextColor.DARK_RED));
            gift.addUnsafeEnchantment(org.bukkit.enchantments.Enchantment.PUNCH, 5);
            gift.addUnsafeEnchantment(org.bukkit.enchantments.Enchantment.FLAME, 1);
            gift.setData(io.papermc.paper.datacomponent.DataComponentTypes.DAMAGE, 375);
        } else if (pos.equals(new Pos(1060, 124, -646))) {
            gift = Items.lore(p, Items.name(p, ItemStack.of(Material.WATER_BUCKET), Msg.t("egg.bucket").color(NamedTextColor.BLUE)), Msg.t("egg.bucket_lore"));
            gift.addUnsafeEnchantment(org.bukkit.enchantments.Enchantment.LUCK_OF_THE_SEA, 10);
        } else if (pos.equals(new Pos(1048, 165, -660))) gift = Items.shop(p, f.team, ShopItem.BEHEADER);
        else return false;
        pos.block(game.world).setType(Material.AIR, false);
        Game.give(p, gift);
        Game.sound(p, "entity.player.levelup", 0.7f, 1.4f);
        return true;
    }

    /** What the team may buy in the dialog, by category. */
    public static List<ShopItem> offers(ShopItem.Category category, Monster team) {
        List<ShopItem> list = new ArrayList<>();
        for (ShopItem i : ShopItem.values()) if (i.category == category && (i.only == null || i.only == team)) list.add(i);
        return list;
    }

    private Shop() {}
}
