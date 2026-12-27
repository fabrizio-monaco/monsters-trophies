package dev.monsterstrophies;

import java.util.EnumMap;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Skull;
import org.bukkit.block.data.Rotatable;
import org.bukkit.entity.Guardian;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** The heads on the tower: stealing, reappearing and bringing them home. */
public final class Trophies {

    private static final BlockFace[] ROTATIONS = {BlockFace.SOUTH, BlockFace.SOUTH_SOUTH_WEST, BlockFace.SOUTH_WEST, BlockFace.WEST_SOUTH_WEST,
        BlockFace.WEST, BlockFace.WEST_NORTH_WEST, BlockFace.NORTH_WEST, BlockFace.NORTH_NORTH_WEST, BlockFace.NORTH, BlockFace.NORTH_NORTH_EAST,
        BlockFace.NORTH_EAST, BlockFace.EAST_NORTH_EAST, BlockFace.EAST, BlockFace.EAST_SOUTH_EAST, BlockFace.SOUTH_EAST, BlockFace.SOUTH_SOUTH_EAST};

    private final Game game;
    /** Match tick at which a stolen trophy reappears. */
    private final Map<Monster, Long> missing = new EnumMap<>(Monster.class);
    private ItemDisplay guardianSeat;
    private final CarriedTrophies carried = new CarriedTrophies();

    public Trophies(Game game) {
        this.game = game;
    }

    public void placeAll() {
        for (Monster m : Monster.values()) place(m);
    }

    private void place(Monster m) {
        setHead(m.trophy.block(game.world), m, m.trophyRotation);
    }

    public static void setHead(Block block, Monster m, int rotation) {
        block.setType(Material.PLAYER_HEAD, false);
        Rotatable data = (Rotatable) block.getBlockData();
        data.setRotation(ROTATIONS[rotation]);
        block.setBlockData(data, false);
        Skull skull = (Skull) block.getState();
        skull.setProfile(Items.profile(m));
        skull.update(true, false);
    }

    public Monster at(Pos pos) {
        for (Monster m : Monster.values()) if (m.trophy.equals(pos)) return m;
        return null;
    }

    public long missingTicks(Monster m) {
        Long until = missing.get(m);
        return until == null ? 0 : Math.max(0, until - game.tick());
    }

    public void start() {
        guardianSeat = game.world.spawn(Layout.GUARDIAN.center(game.world, 0).add(0.5, 0, 0.5), ItemDisplay.class, d -> d.setPersistent(false));
        Guardian guardian = game.world.spawn(guardianSeat.getLocation(), Guardian.class, g -> {
            g.setPersistent(false);
            g.setRemoveWhenFarAway(false);
            g.setInvisible(true);
            g.setInvulnerable(true);
            g.setSilent(true);
            g.getPersistentDataContainer().set(Items.ID, PersistentDataType.STRING, "guardian");
        });
        guardianSeat.addPassenger(guardian);
    }

    public void stop() {
        carried.clear();
        missing.clear();
        if (guardianSeat != null) {
            guardianSeat.getPassengers().forEach(e -> e.remove());
            guardianSeat.remove();
            guardianSeat = null;
        }
    }

    /** Someone broke the head on the tower with a Beheader. */
    public void steal(Player p, Fighter f, Monster m, ItemStack beheader) {
        if (m == f.team) {
            p.sendActionBar(Msg.t("trophy.own"));
            return;
        }
        if (game.lockTicks(f.team) > 0) {
            p.sendActionBar(Msg.t("trophy.locked", Msg.arg("time", Msg.clock(game.lockTicks(f.team) / 20))));
            return;
        }
        beheader.subtract();
        f.stolen++;
        Game.give(p, Items.trophy(p, m));
        take(f.team, Component.text(p.getName(), f.team.color), p.getEyeLocation(), m);
        Game.sound(p, "entity.item.break", 1, 1);
    }

    /** The head leaves the tower: locks the thief's team and tells everyone. */
    void take(Monster team, Component thief, org.bukkit.Location eyes, Monster m) {
        m.trophy.block(game.world).setType(Material.AIR, false);
        missing.put(m, game.tick() + game.settings.trophySeconds() * 20L);
        int lock = game.settings.lockSeconds() * 20;
        game.team(team).lockedUntil = game.tick() + lock;
        for (Player mate : game.online(team)) applyLock(mate, team);

        game.broadcast(Msg.t("trophy.stolen", Msg.arg("monster", m.title()), Msg.arg("player", thief)));
        game.bots.robbed(m);
        for (Player victim : game.online(m)) Game.title(victim, Msg.t("trophy.alert"), Msg.t("trophy.alert_sub", Msg.arg("player", thief)), 100, 2500, 500);
        String cry = switch (m) {
            case SLIME -> "entity.slime.attack";
            case CAVE_SPIDER -> "entity.spider.ambient";
            case BLAZE -> "entity.blaze.death";
            case ENDERMAN -> "entity.enderman.scream";
        };
        for (Player all : game.world.getPlayers()) Game.sound(all, cry, 1, 1);
        var from = m.trophy.center(game.world, 0.4);
        game.world.spawnParticle(Particle.TRAIL, from, 60, 0.4, 0.4, 0.4, 0, new Particle.Trail(eyes, m.bukkitColor(), 25));
        game.world.spawnParticle(Particle.FLASH, from, 1, m.bukkitColor());
        game.ui.refresh();
    }

    /** Shows the mining lock with the original's mining fatigue. */
    public void applyLock(Player p, Monster team) {
        long ticks = game.lockTicks(team);
        if (ticks > 0) p.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, (int) ticks, 4, true, false, true));
    }

    /** Someone used a stolen head on a pedestal. */
    public void bringHome(Player p, Fighter f, ItemStack item, Pos clicked) {
        Monster m = Items.trophyOf(item);
        Pos pedestal = f.team.pedestals().get(m);
        if (m == null || pedestal == null || !(pedestal.equals(clicked) || pedestal.up(1).equals(clicked))) {
            p.sendActionBar(Msg.t("trophy.wrong_place"));
            return;
        }
        if (game.team(f.team).returned.contains(m)) {
            p.sendActionBar(Msg.t("trophy.already"));
            return;
        }
        item.subtract();
        f.returned++;
        deliver(f.team, m);
    }

    /** Puts a trophy on its pedestal in the team's base. */
    void deliver(Monster owner, Monster m) {
        Pos pedestal = owner.pedestals().get(m);
        int rotation = switch (owner) {
            case SLIME -> 6;
            case CAVE_SPIDER -> 14;
            case BLAZE -> 2;
            case ENDERMAN -> 10;
        };
        setHead(game.arena.change(pedestal.up(1)), m, (rotation + 8) % 16);
        game.world.spawnParticle(Particle.TOTEM_OF_UNDYING, pedestal.center(game.world, 1.5), 120, 0.3, 0.5, 0.3, 0.4);
        game.returned(owner, m);
    }

    public void tick() {
        missing.entrySet().removeIf(e -> {
            if (game.tick() < e.getValue()) return false;
            place(e.getKey());
            game.world.spawnParticle(Particle.END_ROD, e.getKey().trophy.center(game.world, 0.4), 40, 0.2, 0.3, 0.2, 0.08);
            return true;
        });
        if (game.tick() % 20 == 0 && game.settings.carrierGlow()) for (Fighter f : game.fighters()) {
            Player p = f.player();
            if (p == null) continue;
            boolean carrying = carrying(p);
            if (carrying && game.tick() % 300 == 0) p.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 40, 0, true, false, false));
        }
        if (game.tick() % 2 == 0) carried.show(game);
    }

    public void hideCarried() {
        carried.clear();
    }

    public static boolean carrying(Player p) {
        for (ItemStack item : p.getInventory().getStorageContents()) if (Items.trophyOf(item) != null) return true;
        return false;
    }

    /** Text above each tower trophy. */
    public Component status(Monster m) {
        long ticks = missingTicks(m);
        return ticks > 0 ? Msg.live("trophy.returns_in", "time", Msg.clock((ticks + 19) / 20)).color(NamedTextColor.GRAY) : m.title();
    }
}
