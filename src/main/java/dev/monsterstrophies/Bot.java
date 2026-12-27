package dev.monsterstrophies;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.DyedItemColor;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.block.Block;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.entity.SplashPotion;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/** One computer player: gathers, buys, builds a bridge, steals a trophy and brings it home, and fights on the way. */
final class Bot {

    private enum Plan { FARM, SHOP, RAID, RETURN }

    private static final String[][] NAMES = {{"Glibber", "Schmodder", "Blubb"}, {"Webster", "Krabbel", "Achtbein"}, {"Funki", "Glut", "Zunder"}, {"Ender", "Zwirbel", "Perla"}};
    /** The bridge starts at the lapis blocks north and south of the jump pad. */
    private static final int BRIDGE_X = 1046, BRIDGE_Y = 88, NORTH = -671, SOUTH = -608;
    private static final int BEHEADER_PRICE = 2, POTION_PRICE = 2, BOW_PRICE = 3, SPECIAL_PRICE = 4;
    /** Iron boots, chestplate and sword; iron leggings; diamond boots and chestplate. */
    private static final int[] GEAR_PRICES = {17, 7, 24};
    private static final Pos PAD = new Pos(1046, 89, -640);

    final Monster team;
    final String name;
    Mannequin body;
    Monster carrying;
    int nuggets;
    int kills;
    int deaths;
    int stolen;
    int returned;
    int stopped;
    private int emeralds;
    private int arrows;
    private int potions;
    private boolean bow;
    private boolean special;
    private long trickAt;
    private int drawing;
    private int diamonds;
    private int blocks;
    private boolean beheader;

    private final Game game;
    private final Bots bots;
    private final Bots.Level level;
    private final int number;
    private final Random random = new Random();
    private final Set<Pos> unreachable = new HashSet<>();

    private Plan plan = Plan.FARM;
    private int step;
    private long until;
    private boolean mine;
    private long earnAt;
    private Layout.Ore ore;
    private boolean inside;
    private int gear;
    private Monster wanted;
    /** Set if the wanted trophy stands on the pedestal of another team. */
    private Trophies.Home goal;
    private int lapis;
    private boolean stored;
    private long respawnAt = -1;
    private int rescues;
    private long age;

    // Movement
    private List<Pos> way = List.of();
    private int next;
    private Vector from;
    private Vector to;
    private double progress;
    private double duration;
    private double arc;
    private int loose;
    private int falling;
    private int stunned;
    private long stunAgain;
    private Location ground;
    private LivingEntity foe;
    private long foeAt;
    private Location ignored;
    private int failures;
    private long thinkAt;

    // Fighting
    private LivingEntity enemy;
    private long chaseUntil;
    private long calmUntil;
    /** Until when this bot neither starts a skirmish with other bots nor is picked for one. */
    private long truceUntil;
    private int fights;
    private long hitAt;
    private long healAt;
    private long readyAt;
    private long fleeUntil;
    private boolean fled;
    private int patience;

    Bot(Game game, Bots bots, Monster team, int number, Bots.Level level) {
        this.game = game;
        this.bots = bots;
        this.team = team;
        this.number = number;
        this.level = level;
        this.name = NAMES[team.ordinal()][number];
        spawn();
        begin(Plan.FARM);
    }

    private void spawn() {
        Location at = team.base.spawn(game.world, team.baseYaw);
        body = game.world.spawn(at, Mannequin.class, m -> {
            m.setPersistent(false);
            m.customName(Component.text(name, team.color));
            m.setCustomNameVisible(true);
            m.setDescription(Msg.t("bots." + level.id()));
            m.addScoreboardTag("bot");
            m.getPersistentDataContainer().set(Items.ID, PersistentDataType.STRING, "bot:" + team.id);
        });
        dress();
        stop();
        inside = false;
        loose = 5;
        falling = 0;
        stunned = 0;
        enemy = null;
        healAt = age + 80;
        truceUntil = age + 300;
        fleeUntil = 0;
        fled = false;
        drawing = 0;
    }

    private void hold(Material item) {
        if (body.getEquipment().getItemInMainHand().getType() != item) body.getEquipment().setItemInMainHand(ItemStack.of(item));
    }

    private void sneak(boolean on) {
        Pose pose = on ? Pose.SNEAKING : Pose.STANDING;
        if (body.getPose() != pose) body.setPose(pose);
    }

    private Material sword() {
        return switch (gear) {
            case 0 -> Material.STONE_SWORD;
            case 1, 2 -> Material.IRON_SWORD;
            default -> Material.DIAMOND_SWORD;
        };
    }

    private void dress() {
        var e = body.getEquipment();
        Material[] set = switch (gear) {
            case 0 -> new Material[] {Material.LEATHER_CHESTPLATE, Material.LEATHER_LEGGINGS, Material.LEATHER_BOOTS};
            case 1 -> new Material[] {Material.IRON_CHESTPLATE, Material.LEATHER_LEGGINGS, Material.IRON_BOOTS};
            case 2 -> new Material[] {Material.IRON_CHESTPLATE, Material.IRON_LEGGINGS, Material.IRON_BOOTS};
            default -> new Material[] {Material.DIAMOND_CHESTPLATE, Material.IRON_LEGGINGS, Material.DIAMOND_BOOTS};
        };
        e.setHelmet(Items.mask(team));
        e.setChestplate(worn(set[0]));
        e.setLeggings(worn(set[1]));
        e.setBoots(worn(set[2]));
        hold(sword());
    }

    private ItemStack worn(Material type) {
        ItemStack item = ItemStack.of(type);
        if (type.name().startsWith("LEATHER")) item.setData(DataComponentTypes.DYED_COLOR, DyedItemColor.dyedItemColor(team.leather));
        return item;
    }

    void remove() {
        if (body != null) body.remove();
        body = null;
        carrying = null;
    }

    boolean alive() {
        return body != null && body.isValid() && !body.isDead();
    }

    String status() {
        String at = alive() ? body.getLocation().getBlockX() + " " + body.getLocation().getBlockY() + " " + body.getLocation().getBlockZ() : "dead";
        return "%s [%s] %s/%d at %s, carrying %s, gear %d, diamonds %d, nuggets %d, blocks %d, emeralds %d, lapis %d, bow %s, arrows %d, potions %d, special %s, beheader %s, rescues %d, fights %d".formatted(name, team.id, plan, step, at, carrying == null ? "-" : carrying.id, gear, diamonds, nuggets, blocks, emeralds, lapis, bow, arrows, potions, special, beheader, rescues, fights);
    }

    // ---- events ----------------------------------------------------------------------------

    void hurt(boolean survives) {
        stop();
        surface();
        // The sticky ball saves its owner from being knocked off the bridge
        loose = special && team == Monster.SLIME && random.nextBoolean() ? 1 : 8;
        if (drawing > 0) {
            drawing = 0;
            body.clearActiveItem();
        }
        if (survives) game.style.cry(body.getLocation(), team, "hurt");
    }

    /**
     * The planned way cuts through the edges of steps. Physics take over after a hit, and a body that is stuck in a
     * block falls right through it, so it has to be on top of the step before that.
     */
    private void surface() {
        Location at = body.getLocation();
        BoundingBox box = body.getBoundingBox();
        double top = at.getY();
        for (int x = (int) Math.floor(box.getMinX()); x <= Math.floor(box.getMaxX()); x++)
            for (int z = (int) Math.floor(box.getMinZ()); z <= Math.floor(box.getMaxZ()); z++)
                for (int y = at.getBlockY() - 1; y <= at.getBlockY() + 1; y++)
                    for (BoundingBox part : game.world.getBlockAt(x, y, z).getCollisionShape().getBoundingBoxes()) {
                        part.shift(x, y, z);
                        if (part.overlaps(box) && part.getMaxY() - at.getY() <= 1.1) top = Math.max(top, part.getMaxY());
                    }
        if (top <= at.getY()) return;
        at.setY(top + 0.01);
        body.teleport(at);
    }

    LivingEntity foe() {
        return age - foeAt < 160 ? foe : null;
    }

    /** Picks up a trophy that somebody else had to leave behind. */
    void grab(Monster trophy) {
        carrying = trophy;
        inside = false;
        begin(Plan.RETURN);
    }

    /** What is in a supply crate. */
    void present() {
        diamonds++;
        emeralds++;
        nuggets += 8;
        thinkAt = age + 10;
    }

    void receive(ShopItem.Currency c, int count) {
        switch (c) {
            case NUGGET -> nuggets += count;
            case DIAMOND -> diamonds += count;
            case EMERALD -> emeralds += count;
            case LAPIS -> lapis += count;
        }
    }

    /** The winner of the fight gets the same share as from a player. */
    void lose(LivingEntity winner) {
        if (carrying != null) game.trophies.drop(carrying, ground, body.getUniqueId(), Component.text(name, team.color), team);
        if (winner != null) game.spoils(winner, carrying != null, game.late() ? java.util.Map.of()
            : java.util.Map.of(Material.GOLD_NUGGET, nuggets, Material.DIAMOND, diamonds, Material.EMERALD, emeralds, Material.LAPIS_LAZULI, lapis));
        game.events.collected(body, winner);
    }

    void attacked(LivingEntity attacker) {
        foe = attacker;
        foeAt = age;
        if (carrying != null || inside) return;
        if (enemy != attacker) {
            readyAt = age + level.reaction / 2;
            if (skirmish(attacker)) chaseUntil = age + 100;
        }
        enemy = attacker;
        if (!skirmish(attacker)) chaseUntil = age + 160;
        // Nobody likes to lose everything they carry: some run home when it gets tight
        if (!fled && body.getHealth() < 9 && random.nextInt(2) == 0) {
            fled = true;
            fleeUntil = age + 180;
        }
    }

    boolean hunts(LivingEntity prey) {
        return enemy == prey && alive() && carrying == null;
    }

    private boolean fleeing() {
        return age < fleeUntil;
    }

    /** Jumps along the planned way are safe, only being knocked down hurts. */
    boolean guided() {
        return falling == 0;
    }

    void stun(int ticks) {
        if (age < stunAgain) return;
        stunAgain = age + ticks + 200;
        stunned = Math.max(stunned, ticks);
    }

    void died(Player killer, Bot rival) {
        game.style.cry(body.getLocation(), team, "death");
        Component victim = Component.text(name, team.color);
        Fighter k = killer == null ? null : game.fighter(killer);
        if (k != null) {
            k.kills++;
            killer.giveExpLevels(game.settings.killLevels());
            Game.sound(killer, "entity.arrow.hit_player", 0.8f, 0.8f);
            killer.sendActionBar(Msg.t("game.kill_reward", Msg.arg("count", game.settings.killLevels())));
            game.broadcast(Msg.t("game.killed", Msg.arg("player", victim), Msg.arg("killer", Component.text(k.name, k.team.color))));
        } else if (rival != null) game.broadcast(Msg.t("game.killed", Msg.arg("player", victim), Msg.arg("killer", Component.text(rival.name, rival.team.color))));
        else game.broadcast(Msg.t(body.getLocation().getY() < 46 ? "game.fell" : "game.died", Msg.arg("player", victim)));
        deaths++;
        body = null;
        carrying = null;
        // The same losses as for players
        if (game.settings.loseBeheader()) beheader = false;
        if (!game.late()) diamonds = nuggets = blocks = emeralds = arrows = lapis = 0;
        respawnAt = age + level.respawn * 20L;
    }

    // ---- tick ------------------------------------------------------------------------------

    void tick() {
        age++;
        if (!alive()) {
            if (respawnAt < 0) respawnAt = age + level.respawn * 20L;
            if (age < respawnAt) return;
            respawnAt = -1;
            carrying = null;
            spawn();
            begin(Plan.FARM);
            return;
        }
        if (body.getLocation().getY() < 45) {
            body.damage(10_000, DamageSource.builder(DamageType.OUT_OF_WORLD).build());
            return;
        }
        if (game.settings.regeneration() && age >= healAt) {
            body.heal(1);
            healAt = age + 80;
        }
        if (carrying != null && game.team(team).returned.contains(carrying)) carrying = null;
        if (age % 10 == number) look();
        if (stunned > 0) {
            stunned--;
            stop();
            return;
        }
        if (loose > 0) loose--;
        if (loose > 0 || moving() == false && !grounded()) {
            // Knocked back or falling: the server's physics move the body
            if (++falling > 200) rescue();
            return;
        }
        falling = 0;
        if (arc == 0) ground = body.getLocation();
        if (fight()) return;
        if (moving()) {
            move();
            return;
        }
        if (age >= thinkAt) act();
        else if (alive() && age % 30 == number * 7) glance();
    }

    private boolean grounded() {
        return body.isOnGround() || body.isInWater() || bots.paths.ground(body.getLocation().toVector()) != null && Math.abs(body.getVelocity().getY()) < 0.1;
    }

    // ---- plans -----------------------------------------------------------------------------

    private void begin(Plan p) {
        plan = p;
        step = 0;
        until = 0;
        failures = 0;
        stop();
    }

    private void act() {
        if (fleeing()) {
            if (reach(team.base, 4)) thinkAt = age + 20;
            return;
        }
        if (tempted()) return;
        switch (plan) {
            case FARM -> farm();
            case SHOP -> shop();
            case RAID -> raid();
            case RETURN -> bringHome();
        }
    }

    /** Trophies on the ground and supply crates are worth a detour, but not for the whole team. */
    private boolean tempted() {
        if (inside || carrying != null || plan == Plan.SHOP && step > 0 || plan == Plan.RAID && step > 0) return false;
        Location at = body.getLocation(), prize = game.trophies.drops.near(team, at, 40);
        if (prize == null && number == 0) prize = game.events.crateNear(at, 75);
        if (prize == null || prize.equals(ignored)) return false;
        Pos target = bots.paths.ground(prize.toVector());
        List<Pos> found = target == null ? null : path(target, p -> near(p, target, 0.9), 12_000);
        if (found == null) {
            ignored = prize;
            return false;
        }
        if (found.size() > 1) follow(found);
        else thinkAt = age + 5;
        return true;
    }

    private boolean needsDiamonds() {
        return !beheader && diamonds < BEHEADER_PRICE;
    }

    private void farm() {
        if (step == 0) {
            if (until == 0) {
                until = 1;
                // Mining is locked for the whole team after a theft
                mine = (needsDiamonds() || helps() && random.nextBoolean()) && game.lockTicks(team) == 0 && nextDiamond() < 600 && !peopleIn(team.mine);
            }
            Monster.Gate gate = mine ? team.mine : team.arenaGate;
            if (!reach(gate.entrance(), 1.2)) return;
            warp(gate.inside());
            inside = true;
            step = 1;
            until = game.tick() + 1200 + random.nextInt(900);
            earnAt = game.tick() + level.nugget;
            thinkAt = age + 10 + random.nextInt(20);
        } else if (mine) mine();
        else arena();
    }

    /** The team's diamonds are the same ores that players would mine, and grow back just as slowly. */
    private void mine() {
        if (step == 2) {
            // Digging
            if (game.resources.readyIn(ore) > 0 || game.lockTicks(team) > 0) {
                step = 1;
                return;
            }
            body.swingMainHand();
            game.world.playSound(body.getLocation(), "block.stone.hit", SoundCategory.BLOCKS, 0.5f, 0.8f);
            thinkAt = age + 5;
            if (game.tick() < until) return;
            game.resources.mine(ore);
            game.world.playSound(body.getLocation(), "block.stone.break", SoundCategory.BLOCKS, 0.8f, 0.8f);
            if (ore.type() == Layout.OreType.DIAMOND) diamonds++;
            else if (ore.type() == Layout.OreType.EMERALD) emeralds++;
            else lapis++;
            step = 1;
            until = game.tick() + 900;
            thinkAt = age + 8 + random.nextInt(15);
            return;
        }
        ore = game.tick() > until || game.lockTicks(team) > 0 ? null : nextOre();
        if (ore == null) {
            leave();
            return;
        }
        hold(Material.STONE_PICKAXE);
        if (!reach(ore.pos().up(-1), 3.2)) {
            // Ores that need a bridge first are left alone
            if (failures > 0) {
                failures = 0;
                thinkAt = age + 1;
                unreachable.add(ore.pos());
            }
            return;
        }
        face(ore.pos().center(game.world, 0.5).toVector().subtract(new Vector(0, 1.6, 0)));
        step = 2;
        until = game.tick() + 25 + level.pause;
    }

    /** People of the own team have the first choice in the mine. */
    private boolean peopleIn(Monster.Gate gate) {
        Location at = gate.inside().center(game.world, 0);
        for (Player p : game.online(team)) if (!p.isDead() && p.getLocation().distanceSquared(at) < 40 * 40 && p.getLocation().distanceSquared(team.base.center(game.world, 0)) > 45 * 45) return true;
        return false;
    }

    private Layout.Ore nextOre() {
        Layout.Ore best = null;
        double bestScore = Double.MAX_VALUE;
        for (Layout.Ore o : Layout.ORES) {
            if (o.owner() != team || unreachable.contains(o.pos()) || game.resources.readyIn(o) > 0 || bots.digs(o, this)) continue;
            // Diamonds first, then emeralds for tricks, others only if they lie on the way
            boolean wanted = o.type() == Layout.OreType.DIAMOND ? needsDiamonds() : o.type() == Layout.OreType.EMERALD && emeralds < emeraldGoal();
            double score = distance(o.pos()) + (o.type() == Layout.OreType.DIAMOND ? 0 : 60);
            if (!wanted && !helps() && (score > 66 || !needsDiamonds())) continue;
            if (score < bestScore) {
                bestScore = score;
                best = o;
            }
        }
        return best;
    }

    private int emeraldGoal() {
        if (level.tricks == 0) return 0;
        if (potions == 0) return POTION_PRICE;
        if (!bow) return BOW_PRICE;
        return level.tricks > 1 && !special ? SPECIAL_PRICE : 0;
    }

    boolean digs(Layout.Ore o) {
        return alive() && inside && mine && ore == o;
    }

    /** Ticks until the team's next diamond has grown back. */
    private long nextDiamond() {
        long ticks = Long.MAX_VALUE;
        for (Layout.Ore o : Layout.ORES) if (o.owner() == team && o.type() == Layout.OreType.DIAMOND && !unreachable.contains(o.pos())) ticks = Math.min(ticks, game.resources.readyIn(o));
        return ticks;
    }

    private void arena() {
        hold(sword());
        // Several team members share the monsters of one arena
        if (game.tick() >= earnAt) {
            nuggets += game.events.goldRush() ? 2 : 1;
            earnAt = game.tick() + level.nugget * (1L + bots.perTeam()) / 2;
        }
        if (game.tick() >= until || nuggets >= 36) {
            leave();
            return;
        }
        Pos here = here();
        if (here != null && random.nextInt(4) == 0) follow(bots.paths.wander(here, random));
        else {
            body.swingMainHand();
            thinkAt = age + 11 + random.nextInt(8);
        }
    }

    private void leave() {
        warp((mine ? team.mine : team.arenaGate).backTarget());
        inside = false;
        ore = null;
        hold(sword());
        begin(!needsDiamonds() && !beheader || nuggets >= 12 || helps() && diamonds + emeralds + lapis >= 3 ? Plan.SHOP : Plan.FARM);
    }

    private void shop() {
        if (step == 0) {
            if (!reach(team.shopPad.up(1), 0.8)) return;
            step = 1;
            thinkAt = age + game.settings.shopSeconds() * 20L;
        } else if (step == 1) {
            warp(team.shop);
            inside = true;
            step = 2;
            stored = false;
            thinkAt = age + 40 + random.nextInt(40);
        } else if (step == 2 && helps() && !stored) {
            // First the common chest, then the own shopping
            Pos chest = Layout.chest(team);
            List<Pos> found = distance(chest) <= 2.4 ? null : path(chest, p -> near(p, chest, 1.8), 4000);
            if (found != null && found.size() > 1) {
                follow(found);
                return;
            }
            stored = true;
            store(chest);
            thinkAt = age + 30 + random.nextInt(30);
        } else {
            boolean open = padOpen();
            buy(open);
            warp(team.base);
            inside = false;
            wanted = null;
            goal = null;
            // Players do not run off unequipped either
            begin(beheader && gear > 0 && (open || blocks >= 24) && game.lockTicks(team) <= 400 ? Plan.RAID : Plan.FARM);
        }
    }

    /** People in the team can use what this bot gathers. */
    private boolean helps() {
        return !game.online(team).isEmpty();
    }

    /** Half of the gems and nuggets, all of the lapis, and whatever the bot has no use for. */
    private void store(Pos at) {
        if (!(at.block(game.world).getState() instanceof org.bukkit.block.Chest chest)) return;
        boolean equipped = gear >= level.maxGear;
        int d = beheader ? diamonds : diamonds / 2, e = emeraldGoal() == 0 ? emeralds : emeralds / 2, n = equipped ? Math.max(0, nuggets - 8) : gear == 0 ? 0 : nuggets / 2;
        diamonds -= d;
        emeralds -= e;
        nuggets -= n;
        Component list = Component.empty();
        for (ItemStack item : List.of(ItemStack.of(Material.DIAMOND, Math.max(1, d)), ItemStack.of(Material.EMERALD, Math.max(1, e)), ItemStack.of(Material.LAPIS_LAZULI, Math.max(1, lapis)), ItemStack.of(Material.GOLD_NUGGET, Math.max(1, n)))) {
            int count = switch (item.getType()) {
                case DIAMOND -> d;
                case EMERALD -> e;
                case LAPIS_LAZULI -> lapis;
                default -> n;
            };
            if (count == 0) continue;
            chest.getBlockInventory().addItem(item);
            list = list.append(Component.text(" " + count + " ")).append(Msg.icon(item.getType()));
        }
        lapis = 0;
        if (d + e + n == 0 && list.equals(Component.empty())) return;
        face(at.center(game.world, 0.5).toVector());
        body.swingMainHand();
        chest.open();
        game.plugin.getServer().getScheduler().runTaskLater(game.plugin, chest::close, 20);
        for (Player p : game.online(team)) {
            p.sendMessage(Msg.t("bots.stored", Msg.arg("player", Component.text(name, team.color)), Msg.arg("items", list)));
            Game.sound(p, "entity.item.pickup", 0.5f, 1.2f);
        }
    }

    /** At the same prices as for players. */
    private void buy(boolean open) {
        if (needsDiamonds() == false && !beheader) {
            diamonds -= BEHEADER_PRICE;
            beheader = true;
        }
        if (gear == 0 && nuggets >= GEAR_PRICES[0]) upgrade();
        while (!open && gear > 0 && blocks < 30 && nuggets >= 4) {
            nuggets -= 4;
            blocks += 8;
        }
        while (gear > 0 && gear < level.maxGear && (open || blocks >= 24) && nuggets >= GEAR_PRICES[gear]) upgrade();
        if (level.tricks > 0) {
            if (potions == 0 && emeralds >= POTION_PRICE) {
                emeralds -= POTION_PRICE;
                potions = 1;
            }
            if (!bow && emeralds >= BOW_PRICE) {
                emeralds -= BOW_PRICE;
                bow = true;
            }
            if (level.tricks > 1 && !special && emeralds >= SPECIAL_PRICE) {
                emeralds -= SPECIAL_PRICE;
                special = true;
            }
            while (bow && arrows < 8 && nuggets > (open ? 0 : 8)) {
                nuggets--;
                arrows++;
            }
        }
        dress();
    }

    /** Everything the shop has to offer at this level, for testing. */
    void arm() {
        gear = level.maxGear;
        bow = level.tricks > 0;
        arrows = bow ? 8 : 0;
        potions = bow ? 1 : 0;
        special = level.tricks > 1;
        if (alive()) dress();
    }

    private void upgrade() {
        nuggets -= GEAR_PRICES[gear];
        gear++;
    }

    private boolean padOpen() {
        return bots.paths.find(team.base, PAD, p -> near(p, PAD, 1.5), 60_000) != null;
    }

    private void raid() {
        // Mining and beheading are locked for the whole team after a theft
        if (!beheader || game.lockTicks(team) > 400) {
            begin(Plan.FARM);
            return;
        }
        if (goal != null && !game.trophies.robbable(team, goal)) wanted = null;
        if (wanted == null || goal == null && game.trophies.missingTicks(wanted) > 0) {
            goal = chooseHome();
            wanted = goal != null ? goal.trophy() : choose();
        }
        if (wanted == null) {
            thinkAt = age + 40;
            return;
        }
        Pos trophy = goal != null ? goal.spot() : wanted.trophy;
        if (distance(trophy) > 2.6 || step == 0) {
            step = 0;
            List<Pos> found = path(trophy, p -> near(p, trophy, 2.3), 60_000);
            if (found == null && goal != null) {
                goal = null;
                wanted = null;
                thinkAt = age + 40;
            } else if (found == null) bridge();
            else if (found.size() > 1) follow(found);
            else {
                step = 1;
                hold(Material.DIAMOND_AXE);
                thinkAt = age + 10 + level.pause;
            }
            return;
        }
        // A theft locks the mine: let people of the own team finish there first, but not forever
        if (game.lockTicks(team) > 0 || peopleIn(team.mine) && patience++ < 20) {
            thinkAt = age + 20;
            return;
        }
        patience = 0;
        face(trophy.center(game.world, 0.3).toVector());
        body.swingMainHand();
        beheader = false;
        stolen++;
        if (goal != null) {
            Trophies.Home home = goal;
            goal = null;
            wanted = null;
            carrying = home.trophy() == team ? null : home.trophy();
            hold(sword());
            game.trophies.robbed(team, Component.text(name, team.color), body, home);
            begin(carrying == null ? Plan.FARM : Plan.RETURN);
            return;
        }
        carrying = wanted;
        game.trophies.take(team, Component.text(name, team.color), body.getEyeLocation(), wanted);
        hold(sword());
        wanted = null;
        begin(Plan.RETURN);
    }

    private static boolean holds(Player p, Monster m) {
        for (ItemStack item : p.getInventory().getStorageContents()) if (Items.trophyOf(item) == m) return true;
        return false;
    }

    /** Sometimes a base is the better target, above all that of a team which is about to win. */
    private Trophies.Home chooseHome() {
        if (level.tricks == 0) return null;
        Trophies.Home best = null;
        for (Trophies.Home h : game.trophies.homes()) {
            if (!game.trophies.robbable(team, h)) continue;
            boolean winning = game.team(h.owner()).returned.size() >= game.required(h.owner()).size() - 1;
            if (random.nextDouble() < (winning ? 0.2 : 0.07) && (best == null || h.trophy() != team)) best = h;
        }
        return best;
    }

    private Monster choose() {
        List<Monster> list = new ArrayList<>(game.required(team));
        list.removeIf(m -> game.team(team).returned.contains(m) || game.trophies.missingTicks(m) > 0
            || game.online(team).stream().anyMatch(p -> holds(p, m))
            || bots.all().stream().anyMatch(b -> b != this && b.team == team && (b.wanted == m || b.carrying == m)) && list.size() > 1);
        return list.isEmpty() ? null : list.get(random.nextInt(list.size()));
    }

    private void bringHome() {
        if (carrying == null) {
            begin(Plan.FARM);
            return;
        }
        Pos pedestal = team.pedestals().get(carrying);
        if (!reach(pedestal, 2.5)) return;
        face(pedestal.center(game.world, 1).toVector());
        body.swingMainHand();
        Monster m = carrying;
        carrying = null;
        begin(Plan.FARM);
        returned++;
        game.trophies.deliver(team, m);
    }

    /** Nobody can reach the jump pad yet: extend the bridge by one block. */
    private void bridge() {
        boolean north = team.base.z() < -640;
        int dir = north ? 1 : -1, z = north ? NORTH : SOUTH;
        while (z != PAD.z() && bots.paths.standable(new Pos(BRIDGE_X, BRIDGE_Y, z + dir))) z += dir;
        Pos end = new Pos(BRIDGE_X, BRIDGE_Y, z);
        if (!reach(end, 0.8)) return;
        if (blocks <= 0) {
            sneak(false);
            hold(sword());
            begin(Plan.FARM);
            return;
        }
        sneak(true);
        hold(team.bridge);
        Pos gap = new Pos(BRIDGE_X, BRIDGE_Y - 1, z + dir);
        Block block = gap.block(game.world);
        if (z + dir == PAD.z() || !block.isReplaceable()) {
            failed();
            return;
        }
        blocks--;
        game.arena.change(gap).setType(team.bridge);
        bots.paths.forget(gap);
        face(gap.center(game.world, 1).toVector());
        body.swingMainHand();
        game.world.playSound(gap.center(game.world, 0.5), "block.stone.place", SoundCategory.BLOCKS, 1, 0.8f);
        thinkAt = age + level.build + random.nextInt(4);
    }

    // ---- fighting --------------------------------------------------------------------------

    /** Picks the closest enemy worth a fight. */
    private void look() {
        if (inside || age < readyAt) {
            if (inside) enemy = null;
            return;
        }
        LivingEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Fighter f : game.fighters()) {
            Player p = f.player();
            if (p == null || f.team == team || p.isDead() || p.getGameMode() != GameMode.ADVENTURE || game.tick() < f.protectedUntil || p.hasPotionEffect(PotionEffectType.INVISIBILITY)) continue;
            double d = rated(p, Trophies.carrying(p));
            if (d < bestDistance) {
                bestDistance = d;
                best = p;
            }
        }
        for (Bot b : bots.all()) if (b.team != team && b.alive() && !b.inside) {
            double d = rated(b.body, b.carrying != null);
            if (d < bestDistance) {
                bestDistance = d;
                best = b.body;
            }
        }
        if (best == null) {
            if (age > chaseUntil - 60) enemy = null;
        } else if (enemy != best && age >= calmUntil) {
            enemy = best;
            readyAt = age + level.reaction + random.nextInt(level.reaction);
            chaseUntil = age + (skirmish(best) ? 100 : 200);
            if (skirmish(best)) fights++;
        }
    }

    /** A chance meeting of two computer players, without a theft or an old score to settle. */
    boolean skirmish(LivingEntity e) {
        return e instanceof Mannequin && !bots.grudge(team, e) && !(bots.of(e) instanceof Bot b && b.carrying != null) && !contested(e.getLocation());
    }

    /** People who only pass by to gather resources are left alone below the hard level. Bots fight each other everywhere. */
    private double rated(LivingEntity e, boolean thief) {
        double d = e.getLocation().distance(body.getLocation());
        boolean grudge = bots.grudge(team, e) || game.events.hunted(e);
        if (!thief && !grudge && !(level.aggressive && e instanceof Player) && !contested(e.getLocation()) && !(bots.of(e) instanceof Bot b && age >= truceUntil && age >= b.truceUntil)) return Double.MAX_VALUE;
        if (d > (carrying != null || fleeing() ? 4 : level.sight * (thief ? 2 : 1)) || d > 3 && !body.hasLineOfSight(e)) return Double.MAX_VALUE;
        if (enemy != e && !(grudge && d < 4) && bots.hunters(e, this) >= (skirmish(e) ? 1 : level.hunters + (thief ? 1 : 0))) return Double.MAX_VALUE;
        return thief ? d / 2 : d;
    }

    /** The bridges and the island in the middle. */
    private static boolean contested(Location at) {
        return at.getY() >= 86 && at.getX() > 1014 && at.getX() < 1079 && at.getZ() > NORTH - 1 && at.getZ() < SOUTH + 2;
    }

    /** True while the fight decides where to go. */
    private boolean fight() {
        if (enemy == null || !enemy.isValid() || enemy.isDead() || inside) {
            // One fight is enough for now, the next rival may pass
            if (enemy instanceof Mannequin) truceUntil = age + 300 + random.nextInt(500);
            enemy = null;
            return false;
        }
        if (age > chaseUntil) {
            // Rivals of the computer go their ways after a while, otherwise nobody would ever steal a trophy
            if (skirmish(enemy)) truceUntil = age + 300 + random.nextInt(500);
            enemy = null;
            calmUntil = age + 160;
            stop();
            return false;
        }
        if (age < readyAt) return false;
        if (drawing > 0) {
            draw();
            return true;
        }
        double d = enemy.getLocation().distance(body.getLocation());
        if (d < 3.1 && age >= hitAt && body.hasLineOfSight(enemy)) {
            hitAt = age + level.pause + random.nextInt(6);
            if (!skirmish(enemy)) chaseUntil = Math.max(chaseUntil, age + 60);
            sneak(false);
            hold(sword());
            face(enemy.getLocation().toVector());
            body.swingMainHand();
            // Better swords hit harder, and nobody hits every time
            if (random.nextDouble() >= level.miss) {
                double damage = level.damage + gear * level.gearDamage + (body.hasPotionEffect(PotionEffectType.STRENGTH) ? 2 : 0);
                if (!special || !specialHit()) enemy.damage(damage, body);
            }
            // The enemy may have died, which can even end the match
            if (enemy == null || !alive()) return true;
            // The winner of a skirmish often lets the other one go
            if (skirmish(enemy) && enemy.getHealth() < 7 && random.nextInt(3) > 0) {
                chaseUntil = age - 1;
                return true;
            }
        }
        if (team == Monster.BLAZE && potions > 0 && d < 5 && body.getHealth() < 12) drink(new PotionEffect(PotionEffectType.RESISTANCE, 400, 1), new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 400, 0));
        if (carrying != null || fleeing()) return false;
        if (level.tricks > 0 && !(moving() && arc > 0) && trick(d)) return true;
        if (moving() && arc > 0) {
            move();
            return true;
        }
        if (d < 2.8) {
            if (!moving()) circle();
            if (moving()) move();
            else turn(enemy.getLocation().toVector(), 40);
            return true;
        }
        if (!moving() || age % 10 == 0) {
            Pos target = bots.paths.ground(enemy.getLocation().toVector());
            List<Pos> found = target == null ? null : path(target, p -> near(p, target, 1.5), 1500);
            if (found != null) follow(found);
            else if (!moving()) {
                enemy = null;
                calmUntil = age + 60;
                return false;
            }
        }
        move();
        return true;
    }

    // ---- bow, potions and special items: bought at the same prices, with the same effects as for players --------

    /** True if the bot stops for it. */
    private boolean trick(double d) {
        if (age < trickAt) return false;
        boolean thief = enemy instanceof Player p ? Trophies.carrying(p) : bots.of(enemy) instanceof Bot b && b.carrying != null;
        if (potions > 0) switch (team) {
            // Being paralysed is no fun, so this one is kept for thieves
            case SLIME -> {
                if (thief && d > 2.5 && d < 8) return hurl(ShopItem.STICKY_POTION);
            }
            case CAVE_SPIDER -> {
                if (d > 2.5 && d < 7) return hurl(ShopItem.SPIDER_POISON);
            }
            case BLAZE -> { }
            case ENDERMAN -> {
                if (d < 6) return drink(new PotionEffect(PotionEffectType.STRENGTH, 300, 1));
            }
        }
        if (bow && arrows > 0 && d > 6 && d < 20 && body.hasLineOfSight(enemy)) {
            stop();
            hold(Material.BOW);
            body.startUsingItem(EquipmentSlot.HAND);
            drawing = 22 + level.reaction / 2;
            return true;
        }
        trickAt = age + 10;
        return false;
    }

    private void draw() {
        face(enemy.getLocation().toVector());
        double d = enemy.getLocation().distance(body.getLocation());
        if (d < 4 || !body.hasLineOfSight(enemy)) drawing = 1;
        if (--drawing > 0) return;
        body.clearActiveItem();
        trickAt = age + 40 + random.nextInt(50);
        if (d >= 4 && body.hasLineOfSight(enemy)) {
            arrows--;
            double speed = 2.6;
            Location eyes = body.getEyeLocation();
            // Aims a little ahead of the target and above it, because arrows drop
            Vector aim = enemy.getEyeLocation().toVector().subtract(eyes.toVector()).add(new Vector(0, -0.4 + d * d * 0.0045, 0));
            aim.normalize().add(new Vector(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).multiply(level.spread * 0.6)).normalize();
            Arrow arrow = game.world.spawnArrow(eyes.add(aim.clone().multiply(0.6)), aim, (float) speed, 0);
            arrow.setShooter(body);
            arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
            game.world.playSound(eyes, "entity.arrow.shoot", SoundCategory.PLAYERS, 1, 1);
        }
        hold(sword());
    }

    private boolean hurl(ShopItem type) {
        potions--;
        trickAt = age + 100;
        stop();
        face(enemy.getLocation().toVector());
        body.swingMainHand();
        Location eyes = body.getEyeLocation();
        Vector aim = enemy.getLocation().toVector().subtract(eyes.toVector());
        ThrownPotion potion = game.world.spawn(eyes, SplashPotion.class, t -> {
            t.setItem(Items.brew(type, team));
            t.setShooter(body);
        });
        // Reaches the target after a short arc
        double ticks = Math.max(6, aim.length() * 1.6);
        potion.setVelocity(aim.multiply(1 / ticks).add(new Vector(0, 0.025 * ticks, 0)));
        game.world.playSound(eyes, "entity.splash_potion.throw", SoundCategory.PLAYERS, 0.6f, 0.9f);
        return true;
    }

    private boolean drink(PotionEffect... effects) {
        potions--;
        trickAt = age + 100;
        for (PotionEffect effect : effects) body.addPotionEffect(effect);
        game.world.playSound(body.getLocation(), "entity.generic.drink", SoundCategory.PLAYERS, 0.8f, 1);
        return true;
    }

    /** Sometimes the team's special item is used instead of the sword. */
    private boolean specialHit() {
        if (random.nextInt(3) > 0) return false;
        if (team == Monster.BLAZE && enemy.getFireTicks() <= 0) {
            hold(Material.BLAZE_ROD);
            enemy.damage(1, body);
            if (enemy != null) enemy.setFireTicks(120);
            return true;
        }
        if (team == Monster.ENDERMAN) {
            hold(Material.STICK);
            LivingEntity hit = enemy;
            hit.damage(1, body);
            Vector away = hit.getLocation().toVector().subtract(body.getLocation().toVector()).setY(0);
            if (away.lengthSquared() > 0.01) hit.setVelocity(hit.getVelocity().add(away.normalize().multiply(0.6)));
            return true;
        }
        return false;
    }

    /** Steps sideways around the enemy instead of standing still. */
    private void circle() {
        Pos here = here();
        if (here == null || random.nextInt(4) == 0) return;
        Pos p = new Pos(here.x() + random.nextInt(3) - 1, here.y(), here.z() + random.nextInt(3) - 1);
        double d = p.center(game.world, 0).distance(enemy.getLocation());
        boolean corner = p.x() != here.x() && p.z() != here.z();
        if (p.equals(here) || d < 1.2 || d > 2.9 || !bots.paths.standable(p)
            || corner && !(bots.paths.standable(new Pos(p.x(), p.y(), here.z())) && bots.paths.standable(new Pos(here.x(), p.y(), p.z())))) return;
        follow(List.of(here, p));
    }

    // ---- movement --------------------------------------------------------------------------

    private Pos here() {
        return bots.paths.ground(body.getLocation().toVector());
    }

    private double distance(Pos p) {
        return body.getLocation().toVector().distance(new Vector(p.x() + 0.5, p.y(), p.z() + 0.5));
    }

    private static boolean near(Pos a, Pos b, double r) {
        double dx = a.x() - b.x(), dy = a.y() - b.y(), dz = a.z() - b.z();
        return dx * dx + dy * dy + dz * dz <= r * r;
    }

    private List<Pos> path(Pos target, Predicate<Pos> goal, int limit) {
        Pos here = here();
        return here == null ? null : bots.paths.find(here, target, goal, limit);
    }

    /** True once the bot is there; otherwise it starts walking. */
    private boolean reach(Pos target, double range) {
        if (distance(target) <= range + 0.6) {
            failures = 0;
            return true;
        }
        List<Pos> found = path(target, p -> near(p, target, range), 60_000);
        if (found == null || found.size() < 2) {
            if (found == null) failed();
            else return true;
            return false;
        }
        follow(found);
        return false;
    }

    private void failed() {
        thinkAt = age + 20;
        // Knocked into a corner that is too low to walk in: step out of it
        if (here() == null) {
            Vector at = body.getLocation().toVector();
            Pos exit = null;
            for (int x = -3; x <= 3; x++) for (int y = -1; y <= 1; y++) for (int z = -3; z <= 3; z++) {
                Pos p = new Pos(at.getBlockX() + x, at.getBlockY() + y, at.getBlockZ() + z);
                if (bots.paths.standable(p) && (exit == null || distance(p) < distance(exit))) exit = p;
            }
            if (exit != null) {
                stop();
                from = at;
                to = bots.paths.point(exit);
                progress = 0;
                duration = Math.max(4, distance(exit) / level.speed);
                thinkAt = age;
            }
        }
        if (++failures >= 5) rescue();
    }

    /** Last resort if a bot is stuck: start again at the base. */
    private void rescue() {
        rescues++;
        game.plugin.getLogger().info("Bot stuck, back to base: " + status() + ", exactly %.2f %.2f %.2f, ground %s, falling %d".formatted(body.getX(), body.getY(), body.getZ(), here(), falling));
        failures = 0;
        falling = 0;
        inside = false;
        warp(team.base);
        begin(carrying != null ? Plan.RETURN : plan);
    }

    private void warp(Pos target) {
        stop();
        game.world.spawnParticle(Particle.PORTAL, body.getLocation().add(0, 1, 0), 40, 0.3, 0.6, 0.3, 0.4);
        body.setFallDistance(0);
        body.teleport(target.spawn(game.world, body.getYaw()));
        game.world.playSound(body.getLocation(), "entity.enderman.teleport", SoundCategory.PLAYERS, 0.5f, 1.3f);
        loose = 3;
    }

    private boolean moving() {
        return to != null;
    }

    private void stop() {
        way = List.of();
        to = null;
        arc = 0;
    }

    private void follow(List<Pos> path) {
        if (path.size() < 2) return;
        way = path;
        next = 0;
        sneak(false);
        arrive();
    }

    /** Starts the next section of the way. */
    private void arrive() {
        if (++next >= way.size()) {
            stop();
            return;
        }
        Pos target = way.get(next), before = way.get(next - 1);
        // The bridge may be gone by now
        if (!bots.paths.standable(target)) {
            stop();
            return;
        }
        // Now and then a jump while running, as players do
        if (next + 2 < way.size() && enemy == null && random.nextInt(9) == 0 && hop(before, way.get(next), way.get(next + 1), way.get(next + 2))) {
            next += 2;
            target = way.get(next);
        }
        from = body.getLocation().toVector();
        to = bots.paths.point(target);
        // Nobody walks exactly along the middle of the blocks
        if (next + 1 < way.size() && bots.paths.standable(target)) to.add(new Vector(random.nextDouble() * 0.4 - 0.2, 0, random.nextDouble() * 0.4 - 0.2));
        double flat = Math.hypot(to.getX() - from.getX(), to.getZ() - from.getZ()), dy = to.getY() - from.getY();
        progress = 0;
        arc = 0;
        double boost = special && team == Monster.CAVE_SPIDER && (carrying != null || fleeing()) ? 1.3 : 1;
        // Thieves are slower, like among players
        if (carrying != null && game.settings.chase()) boost *= 0.87;
        double speed = boost * level.speed * (0.94 + random.nextDouble() * 0.12);
        if (enemy != null && fleeing() == false && carrying == null && body.getLocation().distanceSquared(enemy.getLocation()) < 9) speed *= 0.7;
        if (body.getPotionEffect(PotionEffectType.SLOWNESS) != null) speed *= 0.5;
        if (dy > 3) {
            // Thrown up by the jump pad
            arc = 2;
            duration = 30;
            game.world.playSound(body.getLocation(), "entity.breeze.charge", SoundCategory.PLAYERS, 0.5f, 1.4f);
        } else if (dy < -1.5) {
            arc = 0.5;
            duration = Math.max(flat / speed, 6 + Math.sqrt(-dy * 2 / 0.07));
        } else {
            boolean jump = Math.max(Math.abs(target.x() - before.x()), Math.abs(target.z() - before.z())) > 1;
            if (jump) arc = 0.9;
            else if (dy > 0.6) arc = 0.35;
            duration = Math.max(1, Math.max(flat / speed, Math.abs(dy) / 0.2));
        }
    }

    private boolean hop(Pos a, Pos b, Pos c, Pos d) {
        if (a.y() != b.y() || b.y() != c.y() || c.y() != d.y()) return false;
        int dx = b.x() - a.x(), dz = b.z() - a.z();
        if (Math.abs(dx) + Math.abs(dz) != 1 || c.x() - b.x() != dx || c.z() - b.z() != dz || d.x() - c.x() != dx || d.z() - c.z() != dz) return false;
        return bots.paths.standable(d) && bots.paths.roomy(a) && bots.paths.roomy(b) && bots.paths.roomy(c) && bots.paths.roomy(d);
    }

    private void move() {
        if (to == null) return;
        progress = Math.min(1, progress + 1 / duration);
        double t = progress, dy = to.getY() - from.getY();
        // Falls start slowly and get faster
        double height = dy < -1.5 ? dy * t * t : dy * t;
        // and only after leaving the ledge
        double side = dy < -1.5 ? Math.min(1, t * 2.5) : t;
        Location at = body.getLocation();
        at.set(from.getX() + (to.getX() - from.getX()) * side, from.getY() + height + 4 * arc * t * (1 - t), from.getZ() + (to.getZ() - from.getZ()) * side);
        if (Math.hypot(to.getX() - from.getX(), to.getZ() - from.getZ()) > 0.1) {
            // Fighters keep their eyes on the enemy
            boolean watch = enemy != null && carrying == null && !fleeing() && enemy.getLocation().distanceSquared(at) < 25;
            double dx = watch ? enemy.getX() - at.getX() : to.getX() - from.getX(), dz = watch ? enemy.getZ() - at.getZ() : to.getZ() - from.getZ();
            at.setYaw(approach(at.getYaw(), (float) Math.toDegrees(Math.atan2(-dx, dz)), 28));
        }
        at.setPitch(approach(at.getPitch(), 0, 6));
        body.setVelocity(new Vector());
        body.setFallDistance(0);
        body.teleport(at);
        body.setBodyYaw(at.getYaw());
        if (progress >= 1) arrive();
    }

    private static float approach(float now, float goal, float most) {
        float d = ((goal - now) % 360 + 540) % 360 - 180;
        return now + Math.clamp(d, -most, most);
    }

    private void turn(Vector target, float most) {
        Location at = body.getLocation();
        float yaw = approach(at.getYaw(), (float) Math.toDegrees(Math.atan2(at.getX() - target.getX(), target.getZ() - at.getZ())), most);
        body.setRotation(yaw, at.getPitch());
        body.setBodyYaw(yaw);
    }

    /** Looks at people nearby or simply around while waiting. */
    private void glance() {
        for (Player p : game.world.getPlayers()) if (p.getGameMode() == GameMode.ADVENTURE && p.getLocation().distanceSquared(body.getLocation()) < 49) {
            turn(p.getLocation().toVector(), 60);
            return;
        }
        if (plan != Plan.RAID && step != 2) body.setRotation(body.getYaw() + random.nextInt(81) - 40, random.nextInt(21) - 8);
    }

    private void face(Vector target) {
        Location at = body.getLocation();
        double dx = target.getX() - at.getX(), dz = target.getZ() - at.getZ();
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        body.setRotation(yaw, (float) -Math.toDegrees(Math.atan2(target.getY() - at.getY(), Math.hypot(dx, dz))));
        body.setBodyYaw(yaw);
    }
}
