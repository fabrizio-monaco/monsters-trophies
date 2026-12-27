package dev.monsterstrophies;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/** Stolen trophies float large, bright and labelled above whoever carries them. */
final class CarriedTrophies {

    /** Scoreboard tag of the floating heads. */
    static final String TAG = "carried_trophy";

    private record Shown(ItemDisplay head, TextDisplay label) {}

    private final Map<UUID, Map<Monster, Shown>> shown = new HashMap<>();

    void show(Game game) {
        Set<UUID> carriers = new HashSet<>();
        for (Bot b : game.bots.all()) if (b.alive() && b.carrying != null) show(game, b.body, List.of(b.carrying), carriers);
        for (Fighter f : game.fighters()) {
            Player p = f.player();
            if (p == null || p.isDead()) continue;
            List<Monster> trophies = new ArrayList<>();
            for (ItemStack item : p.getInventory().getStorageContents()) {
                Monster m = Items.trophyOf(item);
                if (m != null && !trophies.contains(m)) trophies.add(m);
            }
            if (!trophies.isEmpty()) show(game, p, trophies, carriers);
        }
        shown.entrySet().removeIf(e -> {
            if (carriers.contains(e.getKey())) return false;
            e.getValue().values().forEach(CarriedTrophies::remove);
            return true;
        });
    }

    private void show(Game game, LivingEntity carrier, List<Monster> trophies, Set<UUID> carriers) {
        carriers.add(carrier.getUniqueId());
        Map<Monster, Shown> mine = shown.computeIfAbsent(carrier.getUniqueId(), id -> new HashMap<>());
        mine.entrySet().removeIf(e -> !trophies.contains(e.getKey()) && remove(e.getValue()));
        for (int i = 0; i < trophies.size(); i++) {
            Monster m = trophies.get(i);
            // Above the name tag; several trophies are stacked
            Location at = carrier.getLocation().add(0, carrier.getHeight() + 1.35 + i * 1.4, 0);
            at.setPitch(0);
            at.setYaw(game.tick() * 4 % 360);
            Shown s = mine.computeIfAbsent(m, k -> spawn(game, carrier, k, at));
            s.head.teleport(at);
            s.label.teleport(at.clone().add(0, 0.6, 0));
            if (game.tick() % 4 == 0) game.world.spawnParticle(Particle.DUST, at, 3, 0.4, 0.3, 0.4, 0, new Particle.DustOptions(m.bukkitColor(), 1.3f));
        }
    }

    private static Shown spawn(Game game, LivingEntity carrier, Monster m, Location at) {
        ItemDisplay head = game.world.spawn(at, ItemDisplay.class, d -> {
            d.setItemStack(Items.head(m));
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(1.5f), new AxisAngle4f()));
            d.addScoreboardTag(TAG);
            prepare(d);
        });
        TextDisplay label = game.world.spawn(at, TextDisplay.class, d -> {
            d.text(Msg.t("trophy.name", Msg.arg("monster", m.title())).color(m.color));
            d.setBillboard(Display.Billboard.CENTER);
            d.setBackgroundColor(Color.fromARGB(110, 0, 0, 0));
            prepare(d);
        });
        // The carrier's own view stays free
        if (carrier instanceof Player p) {
            p.hideEntity(game.plugin, head);
            p.hideEntity(game.plugin, label);
        }
        return new Shown(head, label);
    }

    private static void prepare(Display d) {
        d.setPersistent(false);
        d.setTeleportDuration(3);
        d.setBrightness(new Display.Brightness(15, 15));
        d.setViewRange(1.5f);
    }

    private static boolean remove(Shown s) {
        for (Entity e : List.of(s.head, s.label)) e.remove();
        return true;
    }

    void clear() {
        shown.values().forEach(m -> m.values().forEach(CarriedTrophies::remove));
        shown.clear();
    }
}
