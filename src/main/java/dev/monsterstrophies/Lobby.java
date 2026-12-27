package dev.monsterstrophies;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.NamespacedKey;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The lobby and everything that floats: podiums, signs in the air, shopkeepers and the camera tour. */
public final class Lobby {

    /** What a click on an entity does. */
    public static final NamespacedKey ACTION = new NamespacedKey("monsterstrophies", "action");

    private record Label(TextDisplay display, Supplier<Component> text) {}

    private record Stop(double x, double y, double z, float yaw, float pitch, String key) {}

    private static final class Tour {
        ItemDisplay camera;
        int step = -1;
        int ticks;
        boolean cutting;
    }

    /** Camera positions of the original tutorial. */
    private static final List<Stop> STOPS = List.of(
        new Stop(1102, 148, -672, 55, 30, "map"), new Stop(1078, 86, -610, -32, 46, "base"), new Stop(1016, 85, -670, 134, 9, "gates"),
        new Stop(982, 89, -674, 60, 35, "mine"), new Stop(1000, 90, -719, -140, 22, "arena"), new Stop(1090, 73, -605, 90, 0, "shop"),
        new Stop(1049, 90, -613, 36, 40, "bridge"), new Stop(1018, 134, -606, -139, 0, "tower"), new Stop(1045, 156, -646, -17, 1, "trophies"),
        new Stop(1081, 83, -609, -45, 13, "win"));
    private static final int STOP_TICKS = 130;
    /** Longest time a client can smooth a display's movement over. */
    private static final int GLIDE_TICKS = 59;

    private static final double GLIDE_BLOCKS = 2;

    private final Game game;
    private final World world;
    private final List<ItemDisplay> spinning = new ArrayList<>();
    private final List<Label> labels = new ArrayList<>();
    private final Map<UUID, Tour> tours = new HashMap<>();
    
    private float angle;

    public Lobby(Game game) {
        this.game = game;
        this.world = game.world;
        double[] z = {-643.4, -640.8, -638.2, -635.6};
        for (Monster m : Monster.values()) podium(m, new Location(world, 1052.5, 201, z[m.ordinal()]));
        text(new Location(world, 1048, 203.1, -639.5), 1.1f, 1, true, () -> Msg.t("lobby.sign"));
        for (Monster m : Monster.values()) base(m);
        // Names of the invisible armour stands sat about half a block above their position
        for (Layout.Credit c : Layout.CREDITS) text(new Location(world, c.x(), c.y() + 0.75, c.z()), 0.5f, 0.3f, true, () -> Component.text(c.name(), NamedTextColor.WHITE));
        refresh();
    }

    // ---- decoration ------------------------------------------------------------------------

    private void podium(Monster m, Location at) {
        world.spawn(at.clone().add(-0.5, 0, -0.5), BlockDisplay.class, d -> {
            d.setPersistent(false);
            d.setBlock(m.pedestal.createBlockData());
            d.setTransformation(new Transformation(new Vector3f(0.05f, 0, 0.05f), new AxisAngle4f(), new Vector3f(0.9f, 0.6f, 0.9f), new AxisAngle4f()));
        });
        spinning.add(head(at.clone().add(0, 1.55, 0), m, 1.9f, 1));
        text(at.clone().add(0, 2.1, 0), 0.6f, 1, false, () -> podiumText(m));
        world.spawn(at, Interaction.class, i -> {
            i.setPersistent(false);
            i.setInteractionWidth(1.5f);
            i.setInteractionHeight(2.8f);
            i.setResponsive(true);
            i.getPersistentDataContainer().set(ACTION, PersistentDataType.STRING, "join:" + m.id);
        });
    }

    private Component podiumText(Monster m) {
        Component text = m.team();
        List<Player> members = game.online(m);
        // The ceiling leaves room for a few names only
        for (Player p : members.subList(0, Math.min(3, members.size()))) text = text.append(Component.newline()).append(Component.text(p.getName(), NamedTextColor.WHITE));
        if (members.size() > 3) text = text.append(Component.newline()).append(Component.text("+" + (members.size() - 3), NamedTextColor.GRAY));
        return text.append(Component.newline()).append(game.isReady(m) ? Msg.t("lobby.podium_ready") : Msg.t("lobby.podium_click"));
    }

    private void base(Monster m) {
        // Name high above the island, readable from the other bases
        text(m.base.center(world, 26), 7, 4, true, m::team);
        text(m.mine.entrance().center(world, 2.6), 1, 0.8f, true, () -> Msg.t("label.mine", Msg.arg("team", m.team())));
        text(m.arenaGate.entrance().center(world, 2.6), 1, 0.8f, true, () -> Msg.t("label.arena", Msg.arg("team", m.team())));
        text(m.mine.backPlate().center(world, 1.8), 1, 0.6f, true, () -> Msg.t("label.back"));
        text(m.arenaGate.backPlate().center(world, 1.8), 1, 0.6f, true, () -> Msg.t("label.back"));
        text(m.shopExit.center(world, 1.8), 1, 0.4f, true, () -> Msg.t("label.back"));
        text(m.shopPad.center(world, 2.4), 1, 0.6f, true, () -> Msg.t("label.shop", Msg.arg("seconds", game.settings.shopSeconds())));
        text(m.trophy.center(world, 1.9), 0.9f, 0.6f, true, () -> game.trophies.status(m));
        m.pedestals().forEach((trophy, pos) -> text(pos.center(world, 2.2), 0.8f, 0.5f, true, () -> {
            Game.Team t = game.team(m);
            return trophy.title().append(t != null && t.returned.contains(trophy) ? Component.text(" ✔" + game.trophies.shield(m, trophy), NamedTextColor.GREEN) : Component.empty());
        }));

        // The locator bar shows every base in its team colour
        ArmorStand beacon = world.spawn(m.base.center(world, 1), ArmorStand.class, a -> {
            a.setPersistent(false);
            a.setMarker(true);
            a.setInvisible(true);
            a.setInvulnerable(true);
            a.setGravity(false);
        });
        game.ui.team(m).addEntry(beacon.getUniqueId().toString());
        beacon.getAttribute(Attribute.WAYPOINT_TRANSMIT_RANGE).setBaseValue(500);

        boolean west = m == Monster.SLIME;
        Location keeper = new Location(world, west ? 1077.5 : m.base.x() + 4.5, 71, m.base.z() + 3.5, west ? -90 : 90, 0);
        world.spawn(keeper, Mannequin.class, n -> {
            n.setPersistent(false);
            n.setImmovable(true);
            n.setInvulnerable(true);
            n.customName(Msg.t("label.keeper").color(m.color));
            n.setCustomNameVisible(true);
            n.setDescription(Msg.t("label.keeper_click"));
            n.getEquipment().setHelmet(Items.mask(m));
            for (Material part : List.of(Material.LEATHER_CHESTPLATE, Material.LEATHER_LEGGINGS, Material.LEATHER_BOOTS)) {
                ItemStack item = ItemStack.of(part);
                item.setData(io.papermc.paper.datacomponent.DataComponentTypes.DYED_COLOR, io.papermc.paper.datacomponent.item.DyedItemColor.dyedItemColor(m.leather));
                if (part == Material.LEATHER_CHESTPLATE) n.getEquipment().setChestplate(item);
                else if (part == Material.LEATHER_LEGGINGS) n.getEquipment().setLeggings(item);
                else n.getEquipment().setBoots(item);
            }
            n.getEquipment().setItemInMainHand(ItemStack.of(Material.GOLD_NUGGET));
            n.getPersistentDataContainer().set(ACTION, PersistentDataType.STRING, "shop");
        });
    }

    private ItemDisplay head(Location at, Monster m, float scale, float range) {
        return world.spawn(at, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setItemStack(Items.head(m));
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            d.setViewRange(range);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTransformation(turned(0, scale));
        });
    }

    private static Transformation turned(float radians, float scale) {
        return new Transformation(new Vector3f(), new Quaternionf().rotateY(radians), new Vector3f(scale), new Quaternionf());
    }

    private TextDisplay text(Location at, float scale, float range, boolean bare, Supplier<Component> text) {
        TextDisplay display = world.spawn(at, TextDisplay.class, d -> {
            d.setPersistent(false);
            d.setBillboard(Display.Billboard.CENTER);
            d.setShadowed(true);
            d.setViewRange(range);
            d.setBrightness(new Display.Brightness(15, 15));
            if (bare) d.setBackgroundColor(Color.fromARGB(0));
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(scale), new Quaternionf()));
        });
        labels.add(new Label(display, text));
        return display;
    }

    /** Updates every floating text whose content changed. */
    public void refresh() {
        for (Label l : labels) {
            Component text = l.text.get();
            if (!text.equals(l.display.text())) l.display.text(text);
        }
        game.ui.refresh();
    }

    // ---- players ---------------------------------------------------------------------------

    public void enter(Player p) {
        game.clean(p);
        game.ui.assign(p, game.choice(p));
        p.setGameMode(GameMode.ADVENTURE);
        p.setRespawnLocation(Layout.LOBBY.spawn(world, -90), true);
        p.teleport(new Location(world, 1043.5, 201, -639.5, -90, 0));
        equip(p);
    }

    public void equip(Player p) {
        if (game.phase() != Game.Phase.LOBBY && game.phase() != Game.Phase.COUNTDOWN || tours.containsKey(p.getUniqueId())) return;
        Monster m = game.choice(p);
        var inv = p.getInventory();
        inv.clear();
        inv.setItem(0, tool(p, m == null ? ItemStack.of(Material.NETHER_STAR) : Items.head(m), "teams", "tool.teams"));
        if (m != null) {
            boolean ready = game.isReady(m);
            inv.setItem(1, tool(p, ItemStack.of(ready ? Material.LIME_DYE : Material.GRAY_DYE), "ready", ready ? "tool.unready" : "tool.ready"));
            inv.setHelmet(Items.mask(m));
        }
        inv.setItem(2, tool(p, ItemStack.of(Material.CARVED_PUMPKIN), "bots", "tool.bots"));
        inv.setItem(4, tool(p, ItemStack.of(Material.ENCHANTED_BOOK), "guide", "tool.guide"));
        inv.setItem(5, tool(p, ItemStack.of(Material.SPYGLASS), "tour", "tool.tour"));
        inv.setItem(7, tool(p, ItemStack.of(Material.GOLD_INGOT), "stats", "tool.stats"));
        if (p.hasPermission("monsterstrophies.admin")) inv.setItem(8, tool(p, ItemStack.of(Material.COMPARATOR), "settings", "tool.settings"));
    }

    private static ItemStack tool(Player p, ItemStack item, String action, String key) {
        item.unsetData(io.papermc.paper.datacomponent.DataComponentTypes.EQUIPPABLE);
        return Items.tag(Items.name(p, item, Msg.t(key)), "tool:" + action);
    }

    // ---- camera tour -----------------------------------------------------------------------

    public void tour(Player p) {
        if (game.phase() != Game.Phase.LOBBY || tours.containsKey(p.getUniqueId())) return;
        Tour t = new Tour();
        tours.put(p.getUniqueId(), t);
        p.getInventory().clear();
        p.setGameMode(GameMode.SPECTATOR);
        p.sendMessage(Msg.t("tour.start"));
    }

    /** True while the player watches the tour; changing the camera between two scenes does not count as leaving it. */
    public boolean touring(Player p) {
        Tour t = tours.get(p.getUniqueId());
        return t != null && !t.cutting;
    }

    public void endTour(Player p, boolean toLobby) {
        Tour t = tours.remove(p.getUniqueId());
        if (t == null) return;
        if (p.getGameMode() == GameMode.SPECTATOR) p.setSpectatorTarget(null);
        if (t.camera != null) t.camera.remove();
        if (toLobby) enter(p);
    }

    public void stopTours() {
        for (UUID id : List.copyOf(tours.keySet())) if (org.bukkit.Bukkit.getPlayer(id) instanceof Player p) endTour(p, false);
    }

    private void tickTour(Player p, Tour t) {
        if (t.ticks % STOP_TICKS == 0) {
            if (++t.step >= STOPS.size()) {
                endTour(p, true);
                return;
            }
            Stop s = STOPS.get(t.step);
            cut(p, t, s);
            Game.title(p, Msg.t("tour." + s.key + ".title"), Component.empty(), 500, 2200, 600);
            p.sendMessage(Msg.t("tour." + s.key));
            Game.sound(p, "block.amethyst_block.chime", 0.8f, 0.8f + t.step * 0.06f);
        }
        int scene = t.ticks % STOP_TICKS;
        if (scene == 4) p.setSpectatorTarget(t.camera);
        if (scene == 8) t.camera.teleport(view(STOPS.get(t.step), 0.5));
        if (scene == 8 + GLIDE_TICKS) t.camera.teleport(view(STOPS.get(t.step), 1));
        t.ticks++;
    }

    /**
     * Starts a scene with a new camera next to the player. Moving one camera across the map instead
     * would take it out of the client's tracking range and lose it.
     */
    private void cut(Player p, Tour t, Stop s) {
        t.cutting = true;
        p.setSpectatorTarget(null);
        if (t.camera != null) t.camera.remove();
        Location start = view(s, 0);
        p.teleport(start);
        t.camera = world.spawn(start, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setTeleportDuration(GLIDE_TICKS);
        });
        t.cutting = false;
    }

    /** The camera glides slowly forward and pans a little; progress runs from 0 to 1. */
    private Location view(Stop s, double progress) {
        double yaw = Math.toRadians(s.yaw);
        double forward = (progress - 0.5) * GLIDE_BLOCKS;
        return new Location(world, s.x - Math.sin(yaw) * forward, s.y, s.z + Math.cos(yaw) * forward, s.yaw + (float) (progress - 0.5) * 16, s.pitch);
    }

    // ---- tick ------------------------------------------------------------------------------

    public void tick(long now) {
        for (Map.Entry<UUID, Tour> e : List.copyOf(tours.entrySet())) {
            Player p = org.bukkit.Bukkit.getPlayer(e.getKey());
            if (p == null) {
                if (e.getValue().camera != null) e.getValue().camera.remove();
                tours.remove(e.getKey());
            } else tickTour(p, e.getValue());
        }
        if (now % 40 == 0) {
            angle += (float) Math.PI / 2;
            for (ItemDisplay d : spinning) {
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(40);
                d.setTransformation(turned(angle, d.getTransformation().getScale().x));
            }
        }
        if (now % 20 == 0) refresh();
        if (now % 5 == 0) particles(now);
    }

    private void particles(long now) {
        double turn = now * 0.12;
        for (Monster m : Monster.values()) for (Pos pos : List.of(m.mine.entrance(), m.arenaGate.entrance())) {
            for (int i = 0; i < 3; i++) {
                double a = turn + i * Math.PI * 2 / 3;
                world.spawnParticle(Particle.DUST, pos.center(world, 0.2 + (now % 40) / 20.0).add(Math.cos(a) * 0.8, 0, Math.sin(a) * 0.8), 1, 0, 0, 0, 0, new Particle.DustOptions(m.bukkitColor(), 1.2f));
            }
        }
        Layout.PADS.forEach((pos, type) -> {
            Color color = switch (type) {
                case SUPER_LEAP -> Color.fromRGB(0x6BE9F0);
                case GLIDE -> Color.fromRGB(0xFFD84D);
                default -> Color.fromRGB(0x9CFF9C);
            };
            world.spawnParticle(Particle.DUST, pos.center(world, 0.5), 2, 0.3, 0.4, 0.3, 0, new Particle.DustOptions(color, 0.9f));
        });
    }

    public static String action(Entity e) {
        return e.getPersistentDataContainer().getOrDefault(ACTION, PersistentDataType.STRING, "");
    }
}
