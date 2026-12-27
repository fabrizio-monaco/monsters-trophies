package dev.monsterstrophies;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Everything triggered by standing somewhere: gates, shop pads and jump pads. */
public final class Movement {

    private final Game game;

    public Movement(Game game) {
        this.game = game;
    }

    public void tick() {
        if (!game.running()) return;
        for (Fighter f : java.util.List.copyOf(game.fighters())) {
            Player p = f.player();
            if (p == null || p.isDead() || p.getGameMode() != GameMode.ADVENTURE) continue;
            Location at = p.getLocation();
            if (p.isOnGround() && !at.clone().subtract(0, 0.2, 0).getBlock().isPassable()) f.ground = at;
            if (gates(p, f, at) || shop(p, f, at)) continue;
            pads(p, at);
        }
    }

    private boolean gates(Player p, Fighter f, Location at) {
        for (Monster m : Monster.values()) for (Monster.Gate gate : java.util.List.of(m.mine, m.arenaGate)) {
            if (near(gate.entrance(), at)) {
                if (m == f.team && hiding(p)) return true;
                if (m == f.team) {
                    warp(p, gate.inside(), at.getYaw());
                    return true;
                }
                if (game.tick() % 20 == 0) p.sendActionBar(Msg.t("game.not_yours", Msg.arg("team", m.team())));
            } else if (gate.backPlate().holds(at, 1)) {
                warp(p, gate.backTarget(), at.getYaw());
                // The way out is in the enemy's base, so nobody can be caught while still loading
                if (game.settings.protectionSeconds() > 0 && !Trophies.carrying(p)) protect(p, f);
                return true;
            }
        }
        return false;
    }

    /** Trophies have to stay where others can get at them. */
    private boolean hiding(Player p) {
        if (!game.settings.chase() || !Trophies.carrying(p)) return false;
        if (game.tick() % 20 == 0) p.sendActionBar(Msg.t("trophy.no_hiding"));
        return true;
    }

    private void protect(Player p, Fighter f) {
        f.protectedUntil = game.tick() + game.settings.protectionSeconds() * 20L;
        p.sendActionBar(Msg.t("game.protected", Msg.arg("seconds", game.settings.protectionSeconds())));
    }

    /** The original caught players within one block of the gate. */
    private static boolean near(Pos pos, Location at) {
        double dx = at.getX() - pos.x() - 0.5, dy = at.getY() - pos.y(), dz = at.getZ() - pos.z() - 0.5;
        return dx * dx + dy * dy + dz * dz <= 1.1;
    }

    private void warp(Player p, Pos to, float yaw) {
        Location target = to.spawn(game.world, yaw);
        p.setFallDistance(0);
        game.world.spawnParticle(Particle.PORTAL, p.getLocation().add(0, 1, 0), 40, 0.3, 0.6, 0.3, 0.4);
        p.teleport(target);
        Game.sound(p, "entity.enderman.teleport", 0.6f, 1.3f);
    }

    private boolean shop(Player p, Fighter f, Location at) {
        for (Monster m : Monster.values()) if (m.shopExit.holds(at, 1)) {
            p.teleport(m.base.spawn(game.world, m.baseYaw));
            Game.sound(p, "block.beacon.activate", 0.5f, 1.6f);
            if (f.respawned && game.settings.protectionSeconds() > 0) protect(p, f);
            f.respawned = false;
            return true;
        }
        // Standing on the pad: the block below the feet
        if (!f.team.shopPad.up(1).holds(at, 0.9)) {
            f.shopCharge = 0;
            return false;
        }
        if (hiding(p)) return true;
        int needed = game.settings.shopSeconds() * 20;
        if (++f.shopCharge >= needed) {
            f.shopCharge = 0;
            p.teleport(f.team.shop.spawn(game.world, f.team.shopYaw));
            Game.sound(p, "block.beacon.power_select", 0.6f, 1.5f);
            return true;
        }
        if (f.shopCharge % 4 == 0) {
            int full = f.shopCharge * 10 / needed;
            p.sendActionBar(Msg.t("shop.charging").append(Component.text(" " + "■".repeat(full), f.team.color)).append(Component.text("■".repeat(10 - full), NamedTextColor.DARK_GRAY)));
            if (f.shopCharge % 12 == 0) Game.sound(p, "block.note_block.chime", 0.4f, 0.8f + full * 0.1f);
        }
        return false;
    }

    private void pads(Player p, Location at) {
        for (var e : Layout.PADS.entrySet()) {
            if (!e.getKey().holds(at, 0.6)) continue;
            boolean fresh = !p.hasPotionEffect(PotionEffectType.JUMP_BOOST) && e.getValue() != Layout.PadType.GLIDE;
            switch (e.getValue()) {
                case SUPER_LEAP -> jump(p, 11);
                case LEAP -> jump(p, 4);
                case LIGHT_LEAP -> jump(p, 3);
                case GLIDE -> {
                    if (!p.hasPotionEffect(PotionEffectType.WEAKNESS)) Game.sound(p, "item.elytra.flying", 0.25f, 1.6f);
                    p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 60, 4, true, false, true));
                    p.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 60, 10, true, false, true));
                }
            }
            if (fresh) {
                Game.sound(p, "entity.breeze.charge", 0.5f, 1.4f);
                p.sendActionBar(Msg.t("game.jump"));
            }
            return;
        }
    }

    private static void jump(Player p, int amplifier) {
        p.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 20, amplifier, true, false, false));
    }
}
