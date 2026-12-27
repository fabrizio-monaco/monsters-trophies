package dev.monsterstrophies;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.PigZombie;
import org.bukkit.entity.Player;
import org.bukkit.entity.Skeleton;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Witch;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/** Ore respawns in the mines and monsters in the arenas. */
public final class Resources {

    private static final class Mined {
        long at;
        TextDisplay label;
    }

    private final Game game;
    private final Map<Pos, Layout.Ore> ores = new HashMap<>();
    private final Map<Pos, Mined> mined = new HashMap<>();
    private final Map<Monster, Integer> emptyTicks = new EnumMap<>(Monster.class);

    public Resources(Game game) {
        this.game = game;
        for (Layout.Ore ore : Layout.ORES) ores.put(ore.pos(), ore);
    }

    public void placeOres() {
        for (Layout.Ore ore : Layout.ORES) ore.pos().block(game.world).setType(ore.material(), false);
    }

    public void start() {
        placeOres();
        emptyTicks.clear();
    }

    public void stop() {
        mined.values().forEach(m -> m.label.remove());
        mined.clear();
    }

    public Layout.Ore oreAt(Pos pos) {
        return ores.get(pos);
    }

    public void mine(Player p, Layout.Ore ore) {
        mine(ore);
        Game.give(p, ItemStack.of(ore.type().drop));
        reward(p, ore.type().drop, 1);
        Game.sound(p, "block.amethyst_block.break", 0.8f, 1.2f);
    }

    /** Ticks until this ore can be mined again. */
    long readyIn(Layout.Ore ore) {
        Mined m = mined.get(ore.pos());
        return m == null ? 0 : Math.max(1, m.at - game.tick());
    }

    void mine(Layout.Ore ore) {
        ore.pos().block(game.world).setType(Material.AIR, false);
        int seconds = game.late() ? game.settings.lateOreSeconds() : ore.type().respawnSeconds;
        Mined m = new Mined();
        m.at = game.tick() + seconds * 20L;
        m.label = game.world.spawn(ore.pos().center(game.world, 0.4), TextDisplay.class, d -> {
            d.setPersistent(false);
            d.setBillboard(Display.Billboard.CENTER);
            d.setBackgroundColor(Color.fromARGB(0));
            d.setViewRange(0.25f);
            d.setShadowed(true);
            d.text(label(ore, seconds));
        });
        mined.put(ore.pos(), m);
        game.world.spawnParticle(Particle.BLOCK, ore.pos().center(game.world, 0.5), 25, 0.25, 0.25, 0.25, ore.material().createBlockData());
    }

    private static Component label(Layout.Ore ore, long seconds) {
        return Msg.icon(ore.type().drop).append(Component.text(" " + Msg.clock(seconds)));
    }

    /** In the late phase ores that are already waiting come back sooner too. */
    public void speedUp() {
        long latest = game.tick() + game.settings.lateOreSeconds() * 20L;
        mined.values().forEach(m -> m.at = Math.min(m.at, latest));
    }

    /** All ores are back at once. */
    void ripen() {
        mined.values().forEach(m -> m.at = game.tick());
    }

    public void tick() {
        long now = game.tick();
        mined.entrySet().removeIf(e -> {
            Layout.Ore ore = ores.get(e.getKey());
            Mined m = e.getValue();
            if (now < m.at) {
                if (now % 20 == 0) m.label.text(label(ore, (m.at - now + 19) / 20));
                return false;
            }
            m.label.remove();
            ore.pos().block(game.world).setType(ore.material(), false);
            game.world.spawnParticle(Particle.HAPPY_VILLAGER, ore.pos().center(game.world, 0.5), 12, 0.5, 0.5, 0.5);
            return true;
        });
        if (now % 20 != 0) return;
        for (Monster m : game.teams().keySet()) arena(m, now);
    }

    private void arena(Monster m, long now) {
        Location center = m.arena.center().center(game.world, 0);
        Player target = null;
        for (Player p : game.online(m)) if (p.getGameMode() == GameMode.ADVENTURE && !p.isDead() && p.getLocation().distanceSquared(center) < 24 * 24) target = p;
        if (target == null) {
            // Nobody there: let the arena rest instead of piling up monsters
            if (emptyTicks.merge(m, 20, Integer::sum) == 600) for (LivingEntity e : mobs(m)) e.remove();
            return;
        }
        emptyTicks.put(m, 0);
        int room = game.settings.mobCap() - mobs(m).size();
        if (now % 200 == 0) for (Pos pos : m.arena.zombies()) if (room-- > 0) spawn(Zombie.class, pos, m, target);
        if (now % 400 == 0 && room-- > 0) spawn(Skeleton.class, m.arena.skeleton(), m, target);
        if (now % 1200 == 0 && room-- > 0) spawn(PigZombie.class, m.arena.piglin(), m, target);
        if (now % 3600 == 0) spawn(Witch.class, m.arena.witch(), m, target);
    }

    private java.util.List<LivingEntity> mobs(Monster m) {
        return m.arena.center().center(game.world, 0).getNearbyEntitiesByType(LivingEntity.class, 45, 40).stream()
            .filter(e -> ("arena:" + m.id).equals(e.getPersistentDataContainer().get(Items.ID, PersistentDataType.STRING))).toList();
    }

    private <T extends Mob> void spawn(Class<T> type, Pos pos, Monster m, Player target) {
        Location at = pos.center(game.world, 0);
        game.world.spawn(at, type, mob -> {
            mob.setPersistent(false);
            mob.setRemoveWhenFarAway(false);
            mob.setCanPickupItems(false);
            mob.getEquipment().clear();
            mob.getPersistentDataContainer().set(Items.ID, PersistentDataType.STRING, "arena:" + m.id);
            if (mob instanceof Zombie z) {
                z.setAdult();
                z.setShouldBurnInDay(false);
            }
            if (mob instanceof Skeleton s) {
                s.setShouldBurnInDay(false);
                s.getEquipment().setItemInMainHand(ItemStack.of(Material.BOW));
            }
            if (mob instanceof PigZombie z) {
                z.getEquipment().setItemInMainHand(ItemStack.of(Material.GOLDEN_SWORD));
                z.setAnger(2000);
            }
            mob.setTarget(target);
        });
        game.world.spawnParticle(Particle.TRIAL_SPAWNER_DETECTION, at.add(0, 1, 0), 20, 0.3, 0.6, 0.3, 0);
    }

    public void killed(LivingEntity mob, Player killer) {
        String id = mob.getPersistentDataContainer().getOrDefault(Items.ID, PersistentDataType.STRING, "");
        if (!id.startsWith("arena:") || killer == null || game.fighter(killer) == null) return;
        int nuggets = switch (mob) {
            case Witch w -> 5;
            case PigZombie z -> 3;
            default -> 1;
        } * (game.events.goldRush() ? 2 : 1);
        Game.give(killer, ItemStack.of(Material.GOLD_NUGGET, nuggets));
        if (mob instanceof Skeleton) Game.give(killer, ItemStack.of(Material.ARROW));
        if (mob instanceof Witch) Game.give(killer, ItemStack.of(Material.EMERALD));
        reward(killer, Material.GOLD_NUGGET, nuggets);
        Game.sound(killer, "entity.experience_orb.pickup", 0.5f, 1.3f);
    }

    private static void reward(Player p, Material type, int count) {
        p.sendActionBar(Component.text("+" + count + " ", TextColor.color(0xFFD84D)).append(Msg.icon(type)));
    }
}
