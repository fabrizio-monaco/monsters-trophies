package dev.monsterstrophies;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PotionSplashEvent;

/** Computer opponents, so that the game can be played alone. */
public final class Bots implements Listener {

    /**
     * @param sight how far enemies are noticed
     * @param pause ticks between two hits
     * @param miss share of hits that go wide
     * @param reaction ticks before a newly noticed enemy is attacked
     * @param nugget ticks to earn one gold nugget in the arena
     * @param hunters how many bots may chase the same player at once
     * @param respawn seconds until a dead bot returns
     * @param tricks 0: sword only, 1: also bow and potions, 2: also the special item of the team
     * @param spread how far arrows go astray
     * @param aggressive attacks every player in sight, not only raiders, thieves and attackers
     */
    public enum Level {
        EASY(0.22, 7, 24, 2, 0.5, 0.35, 18, 100, 18, 1, 1, 15, 0, 0.14, false),
        NORMAL(0.25, 10, 17, 3, 0.5, 0.2, 10, 60, 11, 2, 1, 12, 1, 0.09, false),
        HARD(0.28, 14, 11, 5, 1, 0.08, 4, 24, 7, 3, 2, 6, 2, 0.05, true);

        final double speed;
        final double sight;
        final int pause;
        final double damage;
        final double gearDamage;
        final double miss;
        final int reaction;
        final int nugget;
        final int build;
        final int maxGear;
        final int hunters;
        final int respawn;
        final int tricks;
        final double spread;
        final boolean aggressive;

        Level(double speed, double sight, int pause, double damage, double gearDamage, double miss, int reaction, int nugget, int build, int maxGear, int hunters, int respawn, int tricks, double spread, boolean aggressive) {
            this.speed = speed;
            this.sight = sight;
            this.pause = pause;
            this.damage = damage;
            this.gearDamage = gearDamage;
            this.miss = miss;
            this.reaction = reaction;
            this.nugget = nugget;
            this.build = build;
            this.maxGear = maxGear;
            this.hunters = hunters;
            this.respawn = respawn;
            this.tricks = tricks;
            this.spread = spread;
            this.aggressive = aggressive;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private final Game game;
    final Paths paths;
    private final List<Bot> bots = new ArrayList<>();
    /** Until when a team fights back against someone who attacked one of its members. */
    private final Map<Monster, Map<UUID, Long>> grudges = new EnumMap<>(Monster.class);
    private int teams;
    private final Random random = new Random();
    private int perTeam = 1;
    private boolean fill = true;
    private Level level = Level.NORMAL;

    Bots(Game game) {
        this.game = game;
        this.paths = new Paths(game.world);
    }

    // ---- setup -----------------------------------------------------------------------------

    public void setup(int teams, int perTeam, boolean fill, Level level) {
        this.fill = fill;
        this.teams = Math.clamp(teams, 0, 3);
        this.perTeam = Math.clamp(perTeam, 1, 3);
        this.level = level;
    }

    public int teams() {
        return teams;
    }

    public int perTeam() {
        return perTeam;
    }

    public boolean fill() {
        return fill;
    }

    /** Computer team mates for a team of people, so that all teams have the same size. */
    int mates(int people) {
        return teams > 0 && fill && people > 0 ? Math.max(0, perTeam - people) : 0;
    }

    public Level level() {
        return level;
    }

    /** The free teams that the computer will play. */
    public Set<Monster> planned() {
        Set<Monster> set = EnumSet.noneOf(Monster.class);
        for (Monster m : Monster.values()) if (set.size() < teams && game.online(m).isEmpty()) set.add(m);
        return set;
    }

    // ---- match -----------------------------------------------------------------------------

    void start(Map<Monster, Integer> plan) {
        clear();
        paths.clear();
        plan.forEach((m, count) -> {
            for (int i = 0; i < count; i++) bots.add(new Bot(game, this, m, i, level));
        });
    }

    void tick() {
        // A copy, because winning ends the match and clears the list
        for (Bot b : List.copyOf(bots)) {
            if (!game.running()) return;
            b.tick();
        }
    }

    void clear() {
        grudges.clear();
        bots.forEach(Bot::remove);
        bots.clear();
    }

    Collection<Bot> all() {
        return bots;
    }

    boolean plays(Monster m) {
        return bots.stream().anyMatch(b -> b.team == m);
    }

    Bot of(Entity e) {
        if (e == null) return null;
        for (Bot b : bots) if (b.body == e) return b;
        return null;
    }

    void provoke(Monster team, LivingEntity attacker) {
        grudges.computeIfAbsent(team, m -> new HashMap<>()).put(attacker.getUniqueId(), game.tick() + 300);
    }

    boolean grudge(Monster team, Entity e) {
        return grudges.getOrDefault(team, Map.of()).getOrDefault(e.getUniqueId(), 0L) > game.tick();
    }

    long hunters(LivingEntity prey, Bot except) {
        return bots.stream().filter(b -> b != except && b.hunts(prey)).count();
    }

    boolean digs(Layout.Ore ore, Bot except) {
        return bots.stream().anyMatch(b -> b != except && b.digs(ore));
    }

    /** Consolation for a team whose trophy was taken home by others. */
    void console(Monster m, int nuggets) {
        for (Bot b : bots) if (b.team == m) b.nuggets += nuggets;
    }

    // ---- chat ------------------------------------------------------------------------------

    void robbed(Monster m) {
        List<Bot> mates = bots.stream().filter(b -> b.team == m && b.alive()).toList();
        if (!mates.isEmpty() && random.nextInt(3) == 0) say(mates.get(random.nextInt(mates.size())), "bots.chat.robbed" + (1 + random.nextInt(3)));
    }

    void goodbye() {
        for (Bot b : bots) if (random.nextInt(3) == 0) say(b, "bots.chat.end" + (1 + random.nextInt(3)));
    }

    /** People need a moment to type. */
    private void say(Bot b, String key) {
        Component line = Component.text("<", NamedTextColor.GRAY).append(Component.text(b.name, b.team.color)).append(Component.text("> ", NamedTextColor.GRAY)).append(Msg.t(key).color(NamedTextColor.WHITE));
        Bukkit.getScheduler().runTaskLater(game.plugin, () -> game.broadcast(line), 30 + random.nextInt(50));
    }

    // ---- events ----------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        Bot b = of(e.getEntity());
        // Arrows of computer players fly past their own team
        Bot source = of(e.getDamageSource().getCausingEntity());
        if (source != null && source.team == game.teamOf(e.getEntity())) {
            e.setCancelled(true);
            return;
        }
        if (b == null) return;
        Player p = Combat.attacker(e.getDamager());
        Fighter f = p == null ? null : game.fighter(p);
        if (p != null && (f == null || f.team == b.team)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (e.getCause() != EntityDamageEvent.DamageCause.FALL && e.getCause() != EntityDamageEvent.DamageCause.SUFFOCATION) return;
        Bot b = of(e.getEntity());
        if (b != null && b.guided()) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent e) {
        Bot b = of(e.getEntity());
        if (b == null || e.getFinalDamage() <= 0) return;
        if (e.getDamageSource().getCausingEntity() instanceof LivingEntity attacker) {
            // A skirmish between two computer players does not concern the rest of their teams
            if (!b.skirmish(attacker)) provoke(b.team, attacker);
            b.attacked(attacker);
        }
        b.hurt(e.getFinalDamage() < b.body.getHealth());
    }

    @EventHandler
    public void onSplash(PotionSplashEvent e) {
        if (!(e.getPotion().getShooter() instanceof LivingEntity thrower) || game.teamOf(thrower) == null) return;
        for (var hit : e.getAffectedEntities()) {
            Bot b = of(hit);
            if (b == null) continue;
            if (b.team == game.teamOf(thrower)) e.setIntensity(hit, 0);
            else if (Items.id(e.getPotion().getItem()).equals(ShopItem.STICKY_POTION.id())) b.stun((int) Math.round(120 * e.getIntensity(hit)));
        }
    }

    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        Bot b = of(e.getEntity());
        if (b == null) return;
        e.getDrops().clear();
        e.setDroppedExp(0);
        Bot rival = of(e.getDamageSource().getCausingEntity());
        if (rival == null && e.getEntity().getKiller() == null) rival = of(b.foe());
        Fighter killer = e.getEntity().getKiller() == null ? null : game.fighter(e.getEntity().getKiller());
        if (rival != null) rival.kills++;
        if (b.carrying != null && rival != null) rival.stopped++;
        else if (b.carrying != null && killer != null) killer.stopped++;
        LivingEntity winner = rival != null ? rival.body : e.getEntity().getKiller();
        b.lose(winner);
        b.died(e.getEntity().getKiller(), rival);
    }
}
