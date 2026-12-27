package dev.monsterstrophies;

import java.util.EnumMap;
import java.util.List;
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
    final Drops drops;

    public Trophies(Game game) {
        this.game = game;
        this.drops = new Drops(game);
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
        drops.clear();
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
        if (!wants(f.team, m)) {
            p.sendActionBar(Msg.t("trophy.already"));
            return;
        }
        beheader.subtract();
        f.stolen++;
        f.protectedUntil = 0;
        hand(p, m);
        take(f.team, Component.text(p.getName(), f.team.color), p.getEyeLocation(), m);
        Game.sound(p, "entity.item.break", 1, 1);
    }

    /** The head leaves the tower: locks the thief's team and tells everyone. */
    void take(Monster team, Component thief, org.bukkit.Location eyes, Monster m) {
        m.trophy.block(game.world).setType(Material.AIR, false);
        missing.put(m, game.tick() + game.settings.trophySeconds() * 20L);
        lock(team);
        carries(team, m, thief, "trophy.stolen");
        effects(m, m.trophy, eyes);
    }

    private void effects(Monster m, Pos spot, org.bukkit.Location eyes) {
        String cry = switch (m) {
            case SLIME -> "entity.slime.attack";
            case CAVE_SPIDER -> "entity.spider.ambient";
            case BLAZE -> "entity.blaze.death";
            case ENDERMAN -> "entity.enderman.scream";
        };
        for (Player all : game.world.getPlayers()) Game.sound(all, cry, 1, 1);
        var from = spot.center(game.world, 0.4);
        game.world.spawnParticle(Particle.TRAIL, from, 60, 0.4, 0.4, 0.4, 0, new Particle.Trail(eyes, m.bukkitColor(), 25));
        game.world.spawnParticle(Particle.FLASH, from, 1, m.bukkitColor());
        game.ui.refresh();
    }

    /** Mining and beheading are locked for the whole team after a raid. */
    private void lock(Monster team) {
        game.team(team).lockedUntil = game.tick() + game.settings.lockSeconds() * 20L;
        for (Player mate : game.online(team)) applyLock(mate, team);
    }

    // ---- raids on the pedestals ------------------------------------------------------------

    /** A trophy on the pedestal of the team that has brought it home. */
    record Home(Monster owner, Monster trophy, Pos spot) {}

    Home homeAt(Pos pos) {
        for (Home h : homes()) if (h.spot.equals(pos)) return h;
        return null;
    }

    List<Home> homes() {
        List<Home> list = new java.util.ArrayList<>();
        for (Game.Team t : game.teams().values()) for (Monster m : t.returned) list.add(new Home(t.monster, m, t.monster.pedestals().get(m).up(1)));
        return list;
    }

    private long safeTicks(Home h) {
        return Math.max(0, game.team(h.owner).safeUntil.getOrDefault(h.trophy, 0L) - game.tick());
    }

    /** Remaining protection, shown above the pedestal. */
    String shield(Monster owner, Monster m) {
        long ticks = game.running() && game.settings.homeRaids() ? safeTicks(new Home(owner, m, null)) : 0;
        return ticks > 0 ? "  \uD83D\uDEE1 " + Msg.clock((ticks + 19) / 20) : "";
    }

    /** Useful are trophies the team still needs, and its own head, which is then lost for the owner. */
    boolean robbable(Monster team, Home h) {
        return game.settings.homeRaids() && h.owner != team && safeTicks(h) == 0 && game.team(h.owner).returned.contains(h.trophy) && (h.trophy == team || wants(team, h.trophy));
    }

    void rob(Player p, Fighter f, Home h, ItemStack beheader) {
        if (h.owner == f.team || !game.settings.homeRaids()) return;
        if (game.lockTicks(f.team) > 0) {
            p.sendActionBar(Msg.t("trophy.locked", Msg.arg("time", Msg.clock(game.lockTicks(f.team) / 20))));
            return;
        }
        if (safeTicks(h) > 0) {
            p.sendActionBar(Msg.t("trophy.safe", Msg.arg("time", Msg.clock((safeTicks(h) + 19) / 20))));
            return;
        }
        if (!robbable(f.team, h)) {
            p.sendActionBar(Msg.t("trophy.already"));
            return;
        }
        beheader.subtract();
        f.stolen++;
        f.protectedUntil = 0;
        if (h.trophy != f.team) hand(p, h.trophy);
        robbed(f.team, Component.text(p.getName(), f.team.color), p, h);
        Game.sound(p, "entity.item.break", 1, 1);
    }

    /** The pedestal is empty again, and this time the owners really have lost something. */
    void robbed(Monster team, Component thief, org.bukkit.entity.LivingEntity who, Home h) {
        Game.Team victim = game.team(h.owner);
        victim.returned.remove(h.trophy);
        for (Monster m : victim.returned) victim.safeUntil.merge(m, game.tick() + game.settings.safeSeconds() * 20L, Math::max);
        game.arena.change(h.spot).setType(Material.AIR, false);
        lock(team);
        if (h.trophy == team) game.broadcast(Msg.t("trophy.freed", Msg.arg("player", thief), Msg.arg("team", h.owner.team())));
        else carries(team, h.trophy, thief, "trophy.robbed", Msg.arg("team", h.owner.team()));
        for (Player p : game.online(h.owner)) {
            Game.title(p, Msg.t("trophy.alarm"), Msg.t("trophy.alarm_sub", Msg.arg("player", thief), Msg.arg("monster", h.trophy.title())), 100, 3500, 700);
            Game.sound(p, "block.bell.use", 1, 0.8f);
        }
        game.bots.provoke(h.owner, who);
        game.bots.robbed(h.owner);
        effects(h.trophy, h.spot, who.getEyeLocation());
    }

    /** Whether this trophy still brings the team closer to victory. */
    boolean wants(Monster team, Monster m) {
        return game.required(team).contains(m) && !game.team(team).returned.contains(m);
    }

    /** Puts a trophy into the inventory even if it is full. */
    void hand(Player p, Monster m) {
        ItemStack trophy = Items.trophy(p, m);
        if (p.getInventory().firstEmpty() >= 0) {
            p.getInventory().addItem(trophy);
            return;
        }
        int slot = 8;
        while (slot > 0 && trophyOf(p.getInventory().getItem(slot))) slot--;
        ItemStack old = p.getInventory().getItem(slot);
        p.getInventory().setItem(slot, trophy);
        if (old != null) p.getWorld().dropItem(p.getLocation(), old);
    }

    private static boolean trophyOf(ItemStack item) {
        return Items.trophyOf(item) != null;
    }

    /** Tells everyone who has a trophy now, and what that means for them. */
    void carries(Monster team, Monster m, Component thief, String key, net.kyori.adventure.text.ComponentLike... more) {
        List<net.kyori.adventure.text.ComponentLike> args = new java.util.ArrayList<>(List.of(more));
        args.add(Msg.arg("monster", m.title()));
        args.add(Msg.arg("player", thief));
        game.broadcast(Msg.t(key, args.toArray(net.kyori.adventure.text.ComponentLike[]::new)));
        java.util.Set<Monster> open = java.util.EnumSet.copyOf(game.required(team));
        open.removeAll(game.team(team).returned);
        boolean last = open.size() == 1 && open.contains(m);
        for (Player p : game.world.getPlayers()) {
            Monster own = game.teamOf(p);
            if (own == null) continue;
            if (own == team) Game.title(p, Component.empty(), Msg.t("trophy.ours", Msg.arg("monster", m.title())), 100, 2200, 500);
            else if (last) {
                Game.title(p, Msg.t("trophy.last"), Msg.t("trophy.last_sub", Msg.arg("player", thief)), 100, 3500, 700);
                Game.sound(p, "entity.wither.spawn", 0.5f, 1.3f);
            } else if (game.settings.chase()) p.sendActionBar(Msg.t("trophy.chase", Msg.arg("player", thief), Msg.arg("count", game.settings.bounty())));
        }
    }

    /** True while bringing home what this team carries would win the match. */
    private boolean decisive(Monster team, java.util.Collection<Monster> trophies) {
        java.util.Set<Monster> open = java.util.EnumSet.copyOf(game.required(team));
        open.removeAll(game.team(team).returned);
        return open.size() == 1 && trophies.containsAll(open);
    }

    /** The thief was stopped here. */
    void drop(Monster m, org.bukkit.Location ground, java.util.UUID by, Component name, Monster team) {
        if (game.settings.chase() && ground != null && game.running()) drops.add(m, ground, by, name, team);
    }

    /** Takes every trophy from a player and leaves it on the ground. */
    void dropAll(Player p, Fighter f) {
        for (ItemStack item : p.getInventory().getContents()) {
            Monster m = Items.trophyOf(item);
            if (m == null) continue;
            item.setAmount(0);
            drop(m, f.ground, f.id, Component.text(f.name, f.team.color), f.team);
        }
        Monster held = Items.trophyOf(p.getItemOnCursor());
        if (held != null) {
            p.setItemOnCursor(null);
            drop(held, f.ground, f.id, Component.text(f.name, f.team.color), f.team);
        }
    }

    /** The owners recovered it: it is on the tower again at once. */
    void back(Monster m) {
        if (missing.containsKey(m)) missing.put(m, game.tick());
    }

    /** Thieves lose the speed everyone else has, and everyone sees them on the locator bar. */
    private void burden() {
        for (Fighter f : game.fighters()) {
            Player p = f.player();
            if (p == null || p.isDead()) continue;
            List<Monster> list = new java.util.ArrayList<>();
            for (ItemStack item : p.getInventory().getStorageContents()) if (Items.trophyOf(item) instanceof Monster m) list.add(m);
            boolean carrying = !list.isEmpty() && game.settings.chase();
            if (carrying != f.burdened) {
                f.burdened = carrying;
                if (carrying) p.removePotionEffect(PotionEffectType.SPEED);
                else game.fightEffects(p);
                transmit(p, carrying);
            }
            p.setGlowing(carrying && decisive(f.team, list) || game.events.hunted(p));
        }
        for (Bot b : game.bots.all()) if (b.alive()) {
            boolean carrying = b.carrying != null && game.settings.chase();
            transmit(b.body, carrying);
            b.body.setGlowing(carrying && decisive(b.team, List.of(b.carrying)) || game.events.hunted(b.body));
        }
    }

    private static void transmit(org.bukkit.entity.LivingEntity e, boolean on) {
        var range = e.getAttribute(org.bukkit.attribute.Attribute.WAYPOINT_TRANSMIT_RANGE);
        double value = on ? 500 : 0;
        if (range != null && range.getBaseValue() != value) range.setBaseValue(value);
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
        if (game.tick() % 5 == 0) burden();
        drops.tick();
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
