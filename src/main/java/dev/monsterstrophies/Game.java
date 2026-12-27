package dev.monsterstrophies;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.NamespacedKey;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** The single match: phases, teams, timers and the win condition. */
public final class Game {

    public enum Phase { LOBBY, COUNTDOWN, RUNNING, ENDING }

    public static final class Team {
        public final Monster monster;
        public final Set<Monster> returned = EnumSet.noneOf(Monster.class);
        /** Match tick until which the team cannot mine or behead. */
        public long lockedUntil;
        public boolean out;
        /** Match tick until which a trophy cannot be stolen from its pedestal. */
        public final Map<Monster, Long> safeUntil = new EnumMap<>(Monster.class);

        Team(Monster monster) {
            this.monster = monster;
        }
    }

    public final MonstersTrophies plugin;
    public final ArenaWorld arena;
    public final World world;
    public Settings settings;

    private volatile Phase phase = Phase.LOBBY;
    private long tick;
    private int countdown;
    private int endTicks;
    private boolean solo;
    private boolean lateAnnounced;
    private Monster winner;

    /** Team choice in the lobby. */
    private final Map<UUID, Monster> choices = new LinkedHashMap<>();
    private final Set<Monster> ready = EnumSet.noneOf(Monster.class);
    private final Map<UUID, Fighter> fighters = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<Monster, Team> teams = new EnumMap<>(Monster.class);

    public final Trophies trophies;
    public final Events events = new Events(this);
    public final Resources resources;
    public final Ui ui;
    public final Lobby lobby;

    public final MonsterStyle style = new MonsterStyle(this);
    public final Bots bots;
    public final Results results = new Results(this);

    public Game(MonstersTrophies plugin, ArenaWorld arena) {
        this.plugin = plugin;
        this.arena = arena;
        this.world = arena.world();
        this.settings = Settings.from(plugin.getConfig());
        this.bots = new Bots(this);
        this.trophies = new Trophies(this);
        this.resources = new Resources(this);
        this.ui = new Ui(this);
        this.lobby = new Lobby(this);
        resetWorld();
    }

    // ---- queries ---------------------------------------------------------------------------

    public Phase phase() {
        return phase;
    }

    public boolean running() {
        return phase == Phase.RUNNING;
    }

    public long tick() {
        return tick;
    }

    public Fighter fighter(Player p) {
        return fighters.get(p.getUniqueId());
    }

    /** Thread-safe check used while a player is still logging in. */
    public boolean rejoins(UUID id) {
        return phase == Phase.RUNNING && id != null && fighters.containsKey(id);
    }

    /** The team of a player or computer player in this match, or null. */
    public Monster teamOf(Entity e) {
        if (e instanceof Player p) return fighter(p) == null ? null : fighter(p).team;
        Bot b = bots.of(e);
        return b == null ? null : b.team;
    }

    public Collection<Fighter> fighters() {
        return fighters.values();
    }

    public Map<Monster, Team> teams() {
        return teams;
    }

    public Team team(Monster m) {
        return teams.get(m);
    }

    public Monster choice(Player p) {
        return choices.get(p.getUniqueId());
    }

    public boolean isReady(Monster m) {
        return ready.contains(m);
    }

    public Monster winner() {
        return winner;
    }

    public int countdownSeconds() {
        return (countdown + 19) / 20;
    }

    public boolean late() {
        return settings.latePhase() && tick >= settings.lateMinutes() * 1200L;
    }

    public List<Player> online(Monster m) {
        List<Player> list = new ArrayList<>();
        if (phase == Phase.LOBBY || phase == Phase.COUNTDOWN) {
            choices.forEach((id, t) -> {
                if (t == m && Bukkit.getPlayer(id) instanceof Player p) list.add(p);
            });
        } else for (Fighter f : fighters.values()) if (f.team == m && f.player() instanceof Player p) list.add(p);
        return list;
    }

    public long lockTicks(Monster m) {
        Team t = teams.get(m);
        return t == null ? 0 : Math.max(0, t.lockedUntil - tick);
    }

    /** Trophies the team still has to bring home before it wins. */
    public Set<Monster> required(Monster m) {
        Set<Monster> set = settings.shortGame() && teams.size() > 1 ? EnumSet.copyOf(teams.keySet()) : EnumSet.allOf(Monster.class);
        set.remove(m);
        return set;
    }

    /** Sets up computer opponents and marks the player as ready. */
    public void practice(Player p, int teams, int perTeam, boolean fill, Bots.Level level) {
        if (phase != Phase.LOBBY && phase != Phase.COUNTDOWN) {
            p.sendMessage(Msg.t("lobby.running"));
            return;
        }
        bots.setup(teams, perTeam, fill, level);
        if (phase == Phase.COUNTDOWN) {
            phase = Phase.LOBBY;
            broadcast(Msg.t("lobby.cancelled"));
        }
        broadcast(teams == 0 ? Msg.t("bots.off") : Msg.t("bots.set", Msg.arg("teams", bots.teams()), Msg.arg("count", bots.perTeam()), Msg.arg("level", Msg.t("bots." + level.id()))));
        ui.refresh();
        if (teams == 0) return;
        if (choice(p) == null) for (Monster m : Monster.values()) if (online(m).isEmpty()) {
            choose(p, m);
            break;
        }
        if (choice(p) == null) return;
        if (isReady(choice(p))) checkReady();
        else toggleReady(p);
    }

    // ---- lobby -----------------------------------------------------------------------------

    public void choose(Player p, Monster m) {
        if (phase != Phase.LOBBY && phase != Phase.COUNTDOWN) {
            p.sendMessage(Msg.t("lobby.running"));
            return;
        }
        Monster old = m == null ? choices.remove(p.getUniqueId()) : choices.put(p.getUniqueId(), m);
        if (old == m) return;
        if (old != null) unready(old, online(old).isEmpty());
        if (m != null) {
            unready(m, true);
            p.sendMessage(Msg.t("lobby.joined", Msg.arg("team", m.team())));
            sound(p, "block.amethyst_block.chime", 1, 1.2f);
        } else p.sendMessage(Msg.t("lobby.left"));
        ui.assign(p, m);
        lobby.equip(p);
        lobby.refresh();
    }

    public void toggleReady(Player p) {
        Monster m = choice(p);
        if (m == null) {
            p.sendMessage(Msg.t("lobby.choose_first"));
            return;
        }
        if (phase != Phase.LOBBY && phase != Phase.COUNTDOWN) return;
        if (ready.contains(m)) unready(m, true);
        else {
            ready.add(m);
            broadcast(Msg.t("lobby.ready", Msg.arg("team", m.team())));
            for (Player all : world.getPlayers()) sound(all, "block.note_block.pling", 0.7f, 1.6f);
        }
        online(m).forEach(lobby::equip);
        lobby.refresh();
        checkReady();
    }

    private void unready(Monster m, boolean changed) {
        if (!changed) return;
        boolean was = ready.remove(m);
        if (was && !online(m).isEmpty()) broadcast(Msg.t("lobby.unready", Msg.arg("team", m.team())));
        if (phase == Phase.COUNTDOWN) {
            phase = Phase.LOBBY;
            broadcast(Msg.t("lobby.cancelled"));
        }
        online(m).forEach(lobby::equip);
    }

    private void checkReady() {
        Set<Monster> occupied = EnumSet.noneOf(Monster.class);
        for (Monster m : Monster.values()) if (!online(m).isEmpty()) occupied.add(m);
        if (occupied.isEmpty() || occupied.size() + bots.planned().size() < settings.minTeams()) {
            broadcast(Msg.t("lobby.need_teams", Msg.arg("count", settings.minTeams())));
            return;
        }
        if (ready.containsAll(occupied)) beginCountdown();
    }

    public void beginCountdown() {
        if (phase != Phase.LOBBY) return;
        phase = Phase.COUNTDOWN;
        countdown = settings.countdown() * 20;
    }

    // ---- start and end ---------------------------------------------------------------------

    public boolean start() {
        if (phase == Phase.RUNNING || phase == Phase.ENDING) return false;
        fighters.clear();
        teams.clear();
        for (Player p : world.getPlayers()) {
            Monster m = choice(p);
            if (m == null) continue;
            fighters.put(p.getUniqueId(), new Fighter(p, m));
            teams.computeIfAbsent(m, Team::new);
        }
        if (fighters.isEmpty()) {
            phase = Phase.LOBBY;
            return false;
        }
        Set<Monster> computer = bots.planned();
        for (Monster m : computer) teams.put(m, new Team(m));
        Map<Monster, Integer> helpers = new EnumMap<>(Monster.class);
        for (Monster m : Monster.values()) helpers.put(m, computer.contains(m) ? bots.perTeam() : bots.mates(online(m).size()));
        solo = teams.size() < 2;
        tick = 0;
        winner = null;
        lateAnnounced = false;
        phase = Phase.RUNNING;
        world.setDifficulty(settings.difficulty());
        world.setTime(settings.night() ? 17000 : 1000);
        lobby.stopTours();
        resources.start();
        trophies.start();
        bots.start(helpers);
        events.start();
        for (Player p : world.getPlayers()) {
            Fighter f = fighter(p);
            if (f == null) spectate(p);
            else deploy(p, f);
        }
        ui.refresh();
        return true;
    }

    private void deploy(Player p, Fighter f) {
        Monster m = f.team;
        clean(p);
        p.setGameMode(GameMode.ADVENTURE);
        p.setRespawnLocation(m.shop.spawn(world, m.shopYaw), true);
        p.teleport(m.base.spawn(world, m.baseYaw));
        List<ItemStack> armour = Items.starterArmour(p, m);
        p.getInventory().setHelmet(armour.get(0));
        p.getInventory().setChestplate(armour.get(1));
        p.getInventory().setLeggings(armour.get(2));
        p.getInventory().setBoots(armour.get(3));
        p.getInventory().setItem(0, Items.starterSword(p, m));
        p.getInventory().setItem(1, Items.starterPickaxe(p, m));
        p.getInventory().setItem(2, Items.shop(p, m, ShopItem.RESCUE_FEATHER));
        p.getInventory().setHeldItemSlot(0);
        fightEffects(p);
        if (settings.startResistance()) p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 600, 4, true, false, true));
        title(p, m.team(), Msg.t("start.subtitle"), 400, 3000, 800);
        p.sendMessage(Msg.t("start.hint", Msg.arg("enemy", opposite(m).team())));
        sound(p, "event.raid.horn", 60, 1.1f);
        sound(p, "entity.player.levelup", 0.8f, 0.8f);
    }

    /** The base that hides this team's mine and arena. */
    public static Monster opposite(Monster m) {
        return switch (m) {
            case SLIME -> Monster.CAVE_SPIDER;
            case CAVE_SPIDER -> Monster.SLIME;
            case BLAZE -> Monster.ENDERMAN;
            case ENDERMAN -> Monster.BLAZE;
        };
    }

    public void fightEffects(Player p) {
        p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, PotionEffect.INFINITE_DURATION, 0, true, false, false));
        p.setFoodLevel(20);
        p.setSaturation(0);
    }

    public void spectate(Player p) {
        clean(p);
        p.setGameMode(GameMode.SPECTATOR);
        p.teleport(Layout.SPECTATE.spawn(world, 0));
        p.sendMessage(Msg.t("lobby.spectating"));
    }

    /** Resets everything a match or an earlier world may have left on the player. */
    public void clean(Player p) {
        p.closeInventory();
        p.getInventory().clear();
        p.getEnderChest().clear();
        p.setItemOnCursor(null);
        p.clearActivePotionEffects();
        p.setLevel(0);
        p.setExp(0);
        p.setFireTicks(0);
        p.setFallDistance(0);
        p.setGlowing(false);
        p.getAttribute(Attribute.WAYPOINT_TRANSMIT_RANGE).setBaseValue(0);
        p.setFoodLevel(20);
        p.setSaturation(0);
        p.setAbsorptionAmount(0);
        p.setVelocity(new org.bukkit.util.Vector());
        Combat.release(p);
        if (!p.isDead()) p.setHealth(p.getAttribute(Attribute.MAX_HEALTH).getValue());
    }

    public void finish(Monster winner) {
        if (phase != Phase.RUNNING) return;
        phase = Phase.ENDING;
        events.stop();
        trophies.drops.clear();
        this.winner = winner;
        endTicks = settings.resetSeconds() * 20;
        for (Fighter f : fighters.values()) {
            Player p = f.player();
            // Practice against the computer does not count
            if (p == null || !bots.all().isEmpty()) continue;
            boolean won = f.team == winner;
            stat(p, "games", 1);
            if (won) stat(p, "wins", 1);
            stat(p, "kills", f.kills);
            stat(p, "trophies", f.returned);
        }
        for (Player p : world.getPlayers()) {
            if (fighters.containsKey(p.getUniqueId())) p.setGameMode(GameMode.SPECTATOR);
            Component head = winner == null ? Msg.t("end.draw") : Msg.t("end.win", Msg.arg("team", winner.team()));
            title(p, head, Msg.t("end.subtitle", Msg.arg("time", Msg.clock(tick / 20))), 300, 5000, 1500);
            sound(p, fighter(p) != null && fighter(p).team == winner ? "ui.toast.challenge_complete" : "entity.wither.death", 0.8f, 1);
        }
        trophies.hideCarried();
        bots.goodbye();
        List<Results.Line> lines = Results.collect(this, winner);
        List<String> computer = bots.all().stream().filter(b -> b.team == winner).map(b -> b.name).toList();
        bots.clear();
        if (winner != null) {
            style.celebrate(winner);
            results.show(winner, lines);
        }
        summary(computer);
        ui.refresh();
    }

    private void summary(List<String> computer) {
        broadcast(Component.empty());
        broadcast(winner == null ? Msg.t("end.draw") : Msg.t("end.win", Msg.arg("team", winner.team())));
        java.util.stream.Stream.concat(fighters.values().stream().filter(f -> f.team == winner).map(f -> f.name), computer.stream()).map(n -> (Component) Component.text(n, winner.color))
            .reduce((a, b) -> a.append(Component.text(", ")).append(b)).ifPresent(names -> broadcast(Msg.t("end.congrats", Msg.arg("players", names))));
        best("end.mvp_kills", f -> f.kills);
        best("end.mvp_trophies", f -> f.returned);
        broadcast(Msg.t("end.reset", Msg.arg("seconds", settings.resetSeconds())));
    }

    private void best(String key, java.util.function.ToIntFunction<Fighter> value) {
        fighters.values().stream().filter(f -> value.applyAsInt(f) > 0).max(java.util.Comparator.comparingInt(value))
            .ifPresent(f -> broadcast(Msg.t(key, Msg.arg("player", Component.text(f.name, f.team.color)), Msg.arg("count", value.applyAsInt(f)))));
    }

    /** Ends whatever is going on and returns everyone to the lobby. */
    public void toLobby() {
        phase = Phase.LOBBY;
        fighters.clear();
        teams.clear();
        ready.clear();
        winner = null;
        resetWorld();
        choices.keySet().removeIf(id -> Bukkit.getPlayer(id) == null);
        ui.clearBars();
        for (Player p : world.getPlayers()) lobby.enter(p);
        lobby.refresh();
        ui.refresh();
    }

    private void resetWorld() {
        events.stop();
        style.clear();
        results.clear();
        bots.clear();
        trophies.stop();
        resources.stop();
        arena.reset();
        trophies.placeAll();
        resources.placeOres();
        Shop.writeSigns(this);
        world.setTime(settings.night() ? 17000 : 1000);
    }

    // ---- players coming and going ----------------------------------------------------------

    public void join(Player p) {
        Fighter f = fighter(p);
        if (f != null && phase == Phase.RUNNING) {
            f.offlineSince = -1;
            ui.assign(p, f.team);
            f.burdened = false;
            fightEffects(p);
            p.setGameMode(GameMode.ADVENTURE);
            if (f.fled) Bukkit.getScheduler().runTask(plugin, () -> {
                if (!running() || !p.isOnline()) return;
                f.fled = false;
                f.respawned = true;
                p.teleport(f.team.shop.spawn(world, f.team.shopYaw + 180));
                p.setHealth(p.getAttribute(Attribute.MAX_HEALTH).getValue());
            });
            broadcast(Msg.t("game.back", Msg.arg("player", Component.text(f.name, f.team.color))));
        } else if (phase == Phase.RUNNING || phase == Phase.ENDING) {
            ui.assign(p, null);
            spectate(p);
        } else lobby.enter(p);
        ui.show(p);
    }

    public void quit(Player p) {
        Combat.release(p);
        Monster chosen = choices.get(p.getUniqueId());
        if (phase == Phase.LOBBY || phase == Phase.COUNTDOWN) {
            choices.remove(p.getUniqueId());
            if (chosen != null) unready(chosen, true);
            Bukkit.getScheduler().runTask(plugin, lobby::refresh);
            return;
        }
        Fighter f = fighter(p);
        if (f != null && phase == Phase.RUNNING) {
            f.offlineSince = tick;
            // Logging out must not save a trophy or somebody who is about to lose a fight
            LivingEntity foe = foe(f);
            if (settings.chase() && !p.isDead() && (foe != null || Trophies.carrying(p))) {
                if (foe != null) {
                    f.deaths++;
                    f.fled = true;
                    defeated(p, f, foe);
                    broadcast(Msg.t("game.fled", Msg.arg("player", Component.text(f.name, f.team.color))));
                } else trophies.dropAll(p, f);
            }
            broadcast(Msg.t("game.gone", Msg.arg("player", Component.text(f.name, f.team.color)), Msg.arg("time", Msg.clock(settings.reconnectSeconds()))));
        }
    }

    /** Who is to blame if this player falls or leaves now, or null. */
    LivingEntity foe(Fighter f) {
        return f.foe != null && f.foe.isValid() && tick - f.foeAt < 160 && teamOf(f.foe) != null && teamOf(f.foe) != f.team ? f.foe : null;
    }

    /** What a player loses in a defeat, and what the winner gets out of it. */
    void defeated(Player p, Fighter f, LivingEntity killer) {
        boolean late = late(), thief = Trophies.carrying(p);
        trophies.dropAll(p, f);
        Map<Material, Integer> lost = new EnumMap<>(Material.class);
        ItemStack[] items = p.getInventory().getStorageContents();
        for (int i = 0; i < items.length; i++) if (items[i] != null && lost(items[i], late)) {
            lost.merge(items[i].getType(), items[i].getAmount(), Integer::sum);
            items[i] = null;
        }
        p.getInventory().setStorageContents(items);
        ItemStack cursor = p.getItemOnCursor();
        if (!cursor.isEmpty() && lost(cursor, late)) p.setItemOnCursor(null);
        f.foe = null;
        if (killer != null) spoils(killer, thief, lost);
        events.collected(p, killer);
    }

    /** Half of what the loser carried, and a bounty for stopping a thief. */
    void spoils(LivingEntity killer, boolean thief, Map<Material, Integer> lost) {
        int bounty = thief && settings.chase() ? settings.bounty() : 0;
        Bot bot = bots.of(killer);
        for (ShopItem.Currency c : ShopItem.Currency.values()) {
            int count = lost.getOrDefault(c.material, 0) * settings.lootPercent() / 100 + (c == ShopItem.Currency.NUGGET ? bounty : 0);
            if (count <= 0) continue;
            if (bot != null) bot.receive(c, count);
            else if (killer instanceof Player p) {
                give(p, ItemStack.of(c.material, Math.min(count, 64)));
                p.sendMessage(Msg.t(c == ShopItem.Currency.NUGGET && bounty > 0 ? "game.loot_thief" : "game.loot", Msg.arg("count", count), Msg.arg("icon", Msg.icon(c.material))));
            }
        }
    }

    private boolean lost(ItemStack item, boolean late) {
        if (Items.trophyOf(item) != null) return true;
        String id = Items.id(item);
        if (id.equals(ShopItem.BEHEADER.id())) return settings.loseBeheader();
        if (late) return false;
        return id.equals(ShopItem.BRIDGE.id()) || id.equals(ShopItem.RESCUE_FEATHER.id()) || switch (item.getType()) {
            case GOLD_NUGGET, EMERALD, DIAMOND, LAPIS_LAZULI, ARROW -> true;
            default -> false;
        };
    }

    /** Removes a player from the match for good. */
    public void drop(Fighter f) {
        fighters.remove(f.id);
        choices.remove(f.id);
        checkTeams();
    }

    private void checkTeams() {
        if (phase != Phase.RUNNING) return;
        for (Team t : teams.values()) {
            if (!t.out && !bots.plays(t.monster) && fighters.values().stream().noneMatch(f -> f.team == t.monster)) {
                t.out = true;
                broadcast(Msg.t("game.team_out", Msg.arg("team", t.monster.team())));
            }
        }
        List<Team> left = teams.values().stream().filter(t -> !t.out).toList();
        if (left.isEmpty() || fighters.isEmpty()) finish(null);
        else if (left.size() == 1 && !solo) finish(left.getFirst().monster);
        ui.refresh();
    }

    // ---- trophies returned -----------------------------------------------------------------

    public void returned(Monster team, Monster trophy) {
        Team t = teams.get(team);
        t.returned.add(trophy);
        t.safeUntil.put(trophy, tick + settings.safeSeconds() * 20L);
        // Further copies of it are of no use any more
        for (Player p : online(team)) for (ItemStack item : p.getInventory().getStorageContents()) if (Items.trophyOf(item) == trophy) item.setAmount(0);
        broadcast(Msg.t("trophy.returned", Msg.arg("team", team.team()), Msg.arg("monster", trophy.title())));
        for (Player victim : online(trophy)) {
            give(victim, ItemStack.of(Material.GOLD_NUGGET, settings.comebackNuggets()));
            victim.sendMessage(Msg.t("trophy.comeback", Msg.arg("count", settings.comebackNuggets())));
        }
        bots.console(trophy, settings.comebackNuggets());
        for (Player all : world.getPlayers()) sound(all, "block.end_portal.spawn", 0.5f, 1.4f);
        firework(team.pedestals().get(trophy).center(world, 2.5), team.bukkitColor(), trophy.bukkitColor());
        ui.refresh();
        if (t.returned.containsAll(required(team))) finish(team);
    }

    // ---- tick ------------------------------------------------------------------------------

    public void update() {
        switch (phase) {
            case COUNTDOWN -> {
                if (countdown % 20 == 0) {
                    int s = countdown / 20;
                    if (s <= 5 || s == 10) for (Player p : world.getPlayers()) {
                        if (s > 0) title(p, Component.text(s, net.kyori.adventure.text.format.TextColor.lerp(s / 10f, Monster.SLIME.color, Monster.BLAZE.color)), Msg.t("lobby.countdown"), 0, 900, 200);
                        sound(p, "block.note_block.hat", 1, s <= 3 ? 1.6f : 1.1f);
                    }
                }
                if (countdown-- <= 0) start();
            }
            case RUNNING -> {
                tick++;
                resources.tick();
                trophies.tick();
                style.tick();
                events.tick();
                bots.tick();
                if (phase != Phase.RUNNING) return;
                fighters.values().stream().filter(f -> f.offlineSince >= 0 && tick - f.offlineSince > settings.reconnectSeconds() * 20L).toList().forEach(this::drop);
                if (phase != Phase.RUNNING) return;
                if (late() && !lateAnnounced) {
                    lateAnnounced = true;
                    resources.speedUp();
                    broadcast(Msg.t(settings.loseBeheader() ? "game.late" : "game.late_keep", Msg.arg("minutes", settings.lateMinutes())));
                    for (Player p : world.getPlayers()) {
                        title(p, Msg.t("game.late_title"), Msg.t("game.late_subtitle"), 300, 3000, 700);
                        sound(p, "entity.ender_dragon.growl", 0.5f, 1.3f);
                    }
                }
                if (settings.timeLimit() > 0 && tick >= settings.timeLimit() * 1200L) finish(leader());
            }
            case ENDING -> {
                style.turn();
                if (winner != null && endTicks % 25 == 0) for (Player p : online(winner)) firework(p.getLocation().add(0, 2, 0), winner.bukkitColor(), Color.WHITE);
                if (--endTicks <= 0) toLobby();
            }
            default -> { }
        }
        for (Player p : world.getPlayers()) guard(p);
    }

    /** Falling out of the world is quick instead of a long drop. */
    private void guard(Player p) {
        if (p.getLocation().getY() > 40 || p.isDead()) return;
        if (phase == Phase.RUNNING && p.getGameMode() == GameMode.ADVENTURE && fighter(p) != null) {
            p.damage(10_000, DamageSource.builder(DamageType.OUT_OF_WORLD).build());
        } else if (p.getGameMode() == GameMode.SPECTATOR) p.teleport(Layout.SPECTATE.spawn(world, 0));
        else p.teleport(Layout.LOBBY.spawn(world, 0));
    }

    /** The team with the most returned trophies, or null on a tie. */
    private Monster leader() {
        int best = teams.values().stream().mapToInt(t -> t.returned.size()).max().orElse(0);
        List<Team> top = teams.values().stream().filter(t -> t.returned.size() == best).toList();
        return top.size() == 1 ? top.getFirst().monster : null;
    }

    public void skip(long ticks) {
        tick += ticks;
        for (Fighter f : fighters.values()) if (f.player() instanceof Player p) {
            p.removePotionEffect(PotionEffectType.MINING_FATIGUE);
            trophies.applyLock(p, f.team);
        }
    }

    // ---- helpers ---------------------------------------------------------------------------

    public void reloadSettings() {
        settings = Settings.from(plugin.getConfig());
        world.setDifficulty(settings.difficulty());
        world.setTime(settings.night() ? 17000 : 1000);
    }

    public void broadcast(Component message) {
        world.sendMessage(message);
        Bukkit.getConsoleSender().sendMessage(message);
    }

    public static void give(Player p, ItemStack item) {
        p.getInventory().addItem(item).values().forEach(rest -> p.getWorld().dropItem(p.getLocation(), rest, d -> d.setPickupDelay(0)));
    }

    public static void title(Player p, Component title, Component subtitle, long in, long stay, long out) {
        p.showTitle(Title.title(title, subtitle, Title.Times.times(Duration.ofMillis(in), Duration.ofMillis(stay), Duration.ofMillis(out))));
    }

    public static void sound(Player p, String sound, float volume, float pitch) {
        p.playSound(Sound.sound(Key.key(sound), Sound.Source.MASTER, volume, pitch));
    }

    public static void firework(Location at, Color color, Color fade) {
        at.getWorld().spawn(at, Firework.class, f -> {
            var meta = f.getFireworkMeta();
            meta.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.BALL_LARGE).withColor(color).withFade(fade).trail(true).flicker(true).build());
            meta.setPower(1);
            f.setFireworkMeta(meta);
            f.setTicksToDetonate(16);
        });
    }

    public static int stat(Player p, String key, int add) {
        NamespacedKey k = new NamespacedKey("monsterstrophies", "stat_" + key);
        int value = p.getPersistentDataContainer().getOrDefault(k, PersistentDataType.INTEGER, 0) + add;
        if (add != 0) p.getPersistentDataContainer().set(k, PersistentDataType.INTEGER, value);
        return value;
    }
}
