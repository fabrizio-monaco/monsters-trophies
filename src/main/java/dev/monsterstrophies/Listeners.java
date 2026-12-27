package dev.monsterstrophies;

import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import com.destroystokyo.paper.event.player.PlayerStopSpectatingEntityEvent;

/** Translates player actions into game rules. */
public final class Listeners implements Listener {

    private static final Set<Material> USABLE = Set.of(Material.CHEST, Material.TRAPPED_CHEST, Material.ENCHANTING_TABLE);

    private final Game game;
    private final Dialogs dialogs;

    public Listeners(Game game, Dialogs dialogs) {
        this.game = game;
        this.dialogs = dialogs;
    }

    private boolean here(Entity e) {
        return e.getWorld() == game.world;
    }

    private static boolean builder(Player p) {
        return p.getGameMode() == GameMode.CREATIVE && p.hasPermission("monsterstrophies.admin");
    }

    // ---- joining and leaving ---------------------------------------------------------------

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Combat.prepare(p);
        e.joinMessage(Msg.t("chat.join", Msg.arg("player", Component.text(p.getName(), NamedTextColor.WHITE))));
        game.join(p);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        game.lobby.endTour(e.getPlayer(), false);
        e.quitMessage(game.running() && game.fighter(e.getPlayer()) != null ? null : Msg.t("chat.quit", Msg.arg("player", Component.text(e.getPlayer().getName(), NamedTextColor.WHITE))));
        game.quit(e.getPlayer());
    }

    @EventHandler
    public void onStopSpectating(PlayerStopSpectatingEntityEvent e) {
        Player p = e.getPlayer();
        if (game.lobby.touring(p)) game.plugin.getServer().getScheduler().runTask(game.plugin, () -> game.lobby.endTour(p, true));
    }

    // ---- blocks ----------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (!here(p) || builder(p)) return;
        Block block = e.getBlock();
        Pos pos = Pos.of(block);
        Fighter f = game.fighter(p);
        e.setExpToDrop(0);
        e.setDropItems(false);
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (!game.running() || f == null) {
            e.setCancelled(true);
            return;
        }
        Monster trophy = game.trophies.at(pos);
        if (trophy != null) {
            e.setCancelled(true);
            if (Items.id(hand).equals(ShopItem.BEHEADER.id())) game.trophies.steal(p, f, trophy, hand);
            return;
        }
        Trophies.Home home = game.trophies.homeAt(pos);
        if (home != null) {
            e.setCancelled(true);
            if (Items.id(hand).equals(ShopItem.BEHEADER.id())) game.trophies.rob(p, f, home, hand);
            return;
        }
        if (game.lockTicks(f.team) > 0) {
            e.setCancelled(true);
            p.sendActionBar(Msg.t("trophy.locked", Msg.arg("time", Msg.clock(game.lockTicks(f.team) / 20))));
            return;
        }
        Layout.Ore ore = game.resources.oreAt(pos);
        if (ore != null) {
            // The block is replaced one tick later, after the event has removed it
            game.plugin.getServer().getScheduler().runTask(game.plugin, () -> {
                if (game.running()) game.resources.mine(p, ore);
            });
            return;
        }
        boolean bridge = java.util.Arrays.stream(Monster.values()).anyMatch(m -> m.bridge == block.getType());
        if (!bridge) e.setCancelled(true);
        else changed(pos);
    }

    /** Computer players have to look at this block again once it has changed. */
    private void changed(Pos pos) {
        game.plugin.getServer().getScheduler().runTask(game.plugin, () -> game.bots.paths.forget(pos));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        if (!here(p) || builder(p)) return;
        String id = Items.id(e.getItemInHand());
        boolean allowed = game.running() && game.fighter(p) != null && (id.equals(ShopItem.BRIDGE.id())
            || id.equals(ShopItem.BOOKSHELF.id()) && e.getBlockPlaced().getRelative(0, -1, 0).getType() == Items.SHELF_SLOT);
        Pos spot = Pos.of(e.getBlockPlaced());
        if (allowed && id.equals(ShopItem.BRIDGE.id()) && Layout.keepFree(spot)) {
            p.sendActionBar(Msg.t("game.keep_free"));
            allowed = false;
        }
        if (!allowed) {
            e.setCancelled(true);
            return;
        }
        game.arena.remember(Pos.of(e.getBlockPlaced()), e.getBlockReplacedState());
        changed(Pos.of(e.getBlockPlaced()));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!here(p) || builder(p)) return;
        ItemStack item = e.getItem();
        String id = Items.id(item);
        if (id.startsWith("tool:")) {
            e.setCancelled(true);
            if (e.getHand() == EquipmentSlot.HAND && e.getAction() != Action.PHYSICAL) tool(p, id.substring(5));
            return;
        }
        // Not even drawing the bow, which would cost an arrow
        if (item != null && item.getType() == Material.BOW && e.getAction().isRightClick() && Combat.gliding(p)) e.setUseItemInHand(Event.Result.DENY);
        if (id.equals(ShopItem.RESCUE_FEATHER.id())) {
            if (e.getAction().isRightClick()) {
                e.setCancelled(true);
                if (e.getHand() == EquipmentSlot.HAND && game.running() && game.fighter(p) != null) Rescue.use(game, p, game.fighter(p), item);
            }
            return;
        }
        Block block = e.getClickedBlock();
        if (block == null || e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Pos pos = Pos.of(block);
        Fighter f = game.fighter(p);
        if (Items.trophyOf(item) != null) {
            e.setCancelled(true);
            if (e.getHand() == EquipmentSlot.HAND && game.running() && f != null) game.trophies.bringHome(p, f, item, pos);
            return;
        }
        ShopItem sold = Layout.SHOP_SIGNS.get(pos);
        if (sold != null) {
            e.setCancelled(true);
            if (e.getHand() == EquipmentSlot.HAND) Shop.buy(game, p, sold);
            return;
        }
        Material type = block.getType();
        if (type == Material.OAK_WALL_SIGN) {
            e.setCancelled(true);
            if (e.getHand() == EquipmentSlot.HAND && game.running()) Shop.claimEgg(game, p, pos);
            return;
        }
        boolean usable = game.running() && f != null && USABLE.contains(type);
        if (type.isInteractable() && !usable) e.setUseInteractedBlock(Event.Result.DENY);
    }

    private void tool(Player p, String action) {
        switch (action) {
            case "teams" -> dialogs.teams(p);
            case "ready" -> game.toggleReady(p);
            case "guide" -> dialogs.guide(p, 0);
            case "tour" -> game.lobby.tour(p);
            case "bots" -> dialogs.bots(p);
            case "stats" -> dialogs.stats(p);
            case "settings" -> {
                if (p.hasPermission("monsterstrophies.admin")) dialogs.settings(p);
            }
            default -> { }
        }
    }

    // ---- entities --------------------------------------------------------------------------

    @EventHandler
    public void onEntityClick(PlayerInteractEntityEvent e) {
        Player p = e.getPlayer();
        if (!here(p)) return;
        if (!act(p, e.getRightClicked(), e.getHand() == EquipmentSlot.HAND) && builder(p)) return;
        if (!(e.getRightClicked() instanceof LivingEntity) || !Lobby.action(e.getRightClicked()).isEmpty()) e.setCancelled(true);
    }

    /** Left clicks on podiums and merchants; invulnerable entities never cause a damage event. */
    @EventHandler
    public void onAttack(io.papermc.paper.event.player.PrePlayerAttackEntityEvent e) {
        if (here(e.getPlayer()) && act(e.getPlayer(), e.getAttacked(), true)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntityHit(EntityDamageByEntityEvent e) {
        if (!here(e.getEntity()) || !(e.getDamager() instanceof Player p)) return;
        if (e.getEntity() instanceof org.bukkit.entity.EnderCrystal || e.getEntity() instanceof org.bukkit.entity.ItemFrame || e.getEntity() instanceof org.bukkit.entity.ArmorStand) e.setCancelled(!builder(p));
    }

    private boolean act(Player p, Entity target, boolean run) {
        String action = Lobby.action(target);
        if (action.isEmpty()) return false;
        if (!run) return true;
        if (action.startsWith("join:")) game.choose(p, Monster.byId(action.substring(5)));
        else if (action.equals("shop")) dialogs.shop(p, ShopItem.Category.RAID);
        return true;
    }

    @EventHandler
    public void onArmorStand(PlayerArmorStandManipulateEvent e) {
        if (here(e.getPlayer()) && !builder(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onHanging(HangingBreakEvent e) {
        if (here(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler
    public void onExplode(org.bukkit.event.entity.EntityExplodeEvent e) {
        if (here(e.getEntity())) e.blockList().clear();
    }

    @EventHandler(ignoreCancelled = true)
    public void onArrow(org.bukkit.event.entity.EntityDamageEvent e) {
        // Projectiles must not destroy the end crystals and frames of the scenery
        if (here(e.getEntity()) && (e.getEntity() instanceof org.bukkit.entity.EnderCrystal || e.getEntity() instanceof org.bukkit.entity.ItemFrame)) e.setCancelled(true);
    }

    // ---- inventory -------------------------------------------------------------------------

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || !here(p) || builder(p)) return;
        boolean lobby = !game.running() || game.fighter(p) == null;
        boolean offhand = e.getClick() == org.bukkit.event.inventory.ClickType.SWAP_OFFHAND || e.getClickedInventory() == p.getInventory() && e.getSlot() == 40;
        boolean helmet = Items.id(e.getCurrentItem()).equals("helmet");
        if (lobby || offhand || helmet) {
            e.setCancelled(true);
            return;
        }
        // Stolen trophies stay with the thief and cannot be stashed away
        if (e.getView().getTopInventory().getType() != InventoryType.CRAFTING) {
            ItemStack hotbar = e.getHotbarButton() >= 0 ? p.getInventory().getItem(e.getHotbarButton()) : null;
            if (Items.trophyOf(e.getCurrentItem()) != null || Items.trophyOf(e.getCursor()) != null || Items.trophyOf(hotbar) != null) e.setCancelled(true);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || !here(p) || builder(p)) return;
        if (!game.running() || game.fighter(p) == null || Items.trophyOf(e.getOldCursor()) != null || e.getInventorySlots().contains(40)) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (!here(e.getPlayer()) || builder(e.getPlayer())) return;
        ItemStack item = e.getItemDrop().getItemStack();
        if (!game.running() || game.fighter(e.getPlayer()) == null || Items.id(item).equals("helmet")) e.setCancelled(true);
        else if (game.settings.chase() && Items.trophyOf(item) instanceof Monster m) {
            // Passing it on is fine, hiding it is not
            Fighter f = game.fighter(e.getPlayer());
            e.getItemDrop().remove();
            game.trophies.drop(m, f.ground != null ? f.ground : e.getPlayer().getLocation(), f.id, Component.text(f.name, f.team.color), f.team);
        }
    }

    // ---- death -----------------------------------------------------------------------------

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getPlayer();
        Fighter f = game.fighter(p);
        if (!here(p) || f == null) return;
        e.setKeepInventory(true);
        e.setKeepLevel(true);
        e.setShouldDropExperience(false);
        e.getDrops().clear();
        f.deaths++;
        f.shopCharge = 0;
        f.respawned = true;
        Combat.release(p);
        game.style.cry(p, f.team, "death");

        boolean thief = Trophies.carrying(p);
        // Whoever pushed somebody off a bridge gets the credit as well
        LivingEntity foe = e.getDamageSource().getCausingEntity() instanceof LivingEntity direct && game.teamOf(direct) != null && direct != p ? direct : game.foe(f);
        if (game.bots.of(foe) instanceof Bot hunter) {
            hunter.kills++;
            if (thief) hunter.stopped++;
        }
        game.defeated(p, f, foe);

        Component name = Component.text(p.getName(), f.team.color);
        Player killer = foe instanceof Player other ? other : null;
        Fighter k = killer == null ? null : game.fighter(killer);
        if (k != null && k.team != f.team) {
            k.kills++;
            if (thief) k.stopped++;
            killer.giveExpLevels(game.settings.killLevels());
            Game.sound(killer, "entity.arrow.hit_player", 0.8f, 0.8f);
            killer.sendActionBar(Msg.t("game.kill_reward", Msg.arg("count", game.settings.killLevels())));
            e.deathMessage(Msg.t("game.killed", Msg.arg("player", name), Msg.arg("killer", Component.text(k.name, k.team.color))));
        } else if (game.bots.of(foe) instanceof Bot bot) {
            e.deathMessage(Msg.t("game.killed", Msg.arg("player", name), Msg.arg("killer", Component.text(bot.name, bot.team.color))));
        } else if (p.getLocation().getY() < 45) e.deathMessage(Msg.t("game.fell", Msg.arg("player", name)));
        else e.deathMessage(Msg.t("game.died", Msg.arg("player", name)));
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        Fighter f = game.fighter(p);
        if (f == null || game.phase() != Game.Phase.RUNNING) {
            e.setRespawnLocation(new Location(game.world, 1043.5, 201, -639.5, -90, 0));
            return;
        }
        // Facing the plate that leads back to the base
        e.setRespawnLocation(f.team.shop.spawn(game.world, f.team.shopYaw + 180));
        game.plugin.getServer().getScheduler().runTask(game.plugin, () -> {
            game.fightEffects(p);
            game.trophies.applyLock(p, f.team);
        });
        // A quiet reminder, only until people know their way
        if (f.deaths <= 2) game.plugin.getServer().getScheduler().runTaskLater(game.plugin, () -> {
            if (game.running() && p.isOnline()) p.sendActionBar(Msg.t("game.respawn_hint"));
        }, 15);
    }

    @EventHandler
    public void onMobDeath(EntityDeathEvent e) {
        if (!here(e.getEntity()) || e.getEntity() instanceof Player) return;
        e.getDrops().clear();
        e.setDroppedExp(0);
        game.resources.killed(e.getEntity(), e.getEntity().getKiller());
    }
}
