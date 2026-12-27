package dev.monsterstrophies;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.ChunkSnapshot;
import org.bukkit.GameRules;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.block.Sign;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.sign.Side;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/** Unpacks the bundled map, prepares it for the plugin and undoes every change after a match. */
public final class ArenaWorld {

    private static final NamespacedKey KEY = new NamespacedKey("monsterstrophies", "arena");
    private static final int MIN_CX = 58, MAX_CX = 73, MIN_CZ = -49, MAX_CZ = -32;

    /** The original resource pack repainted these blocks; use vanilla blocks that look alike. */
    private static final Map<Material, Material> REPLACE = Map.ofEntries(
        Map.entry(Material.COMMAND_BLOCK, Material.AIR),
        Map.entry(Material.WET_SPONGE, Items.SHELF_SLOT),
        Map.entry(Material.ACACIA_SLAB, Material.CRIMSON_SLAB),
        Map.entry(Material.ACACIA_FENCE, Material.CRIMSON_FENCE),
        Map.entry(Material.RED_SANDSTONE, Material.COBBLESTONE),
        Map.entry(Material.RED_SANDSTONE_SLAB, Material.COBBLESTONE_SLAB),
        Map.entry(Material.BLUE_TERRACOTTA, Material.WARPED_WART_BLOCK),
        Map.entry(Material.GREEN_WOOL, Material.DARK_OAK_WOOD));

    private final JavaPlugin plugin;
    private final World world;
    private final Map<Pos, BlockState> changed = new LinkedHashMap<>();

    public ArenaWorld(JavaPlugin plugin) {
        this.plugin = plugin;
        unpack();
        world = WorldCreator.ofKey(KEY).generator(new VoidGenerator()).generateStructures(false).createWorld();
        if (world == null) throw new IllegalStateException("The arena world could not be loaded");
        world.setAutoSave(false);
        rules();
        prepare();
    }

    public World world() {
        return world;
    }

    /** A pristine copy on every start: nothing a match changes is ever saved. */
    private void unpack() {
        Path folder = Bukkit.getServer().getLevelDirectory().resolve("dimensions").resolve(KEY.namespace()).resolve(KEY.value());
        String map = plugin.getConfig().getString("map", "modern");
        if (plugin.getResource("maps/" + map + ".zip") == null) {
            plugin.getLogger().warning("Unknown map '" + map + "' in config.yml, using 'modern'");
            map = "modern";
        }
        plugin.getLogger().info("Loading the " + map + " map");
        try (InputStream raw = plugin.getResource("maps/" + map + ".zip"); ZipInputStream zip = new ZipInputStream(raw)) {
            Path region = folder.resolve("region");
            Files.createDirectories(region);
            for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
                String name = Path.of(e.getName()).getFileName().toString();
                if (name.endsWith(".mca")) Files.copy(zip, region.resolve(name), StandardCopyOption.REPLACE_EXISTING);
            }
            Path entities = folder.resolve("entities");
            if (Files.isDirectory(entities)) try (var files = Files.newDirectoryStream(entities, "*.mca")) {
                for (Path f : files) Files.delete(f);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not unpack the map", e);
        }
    }

    private void rules() {
        world.setGameRule(GameRules.COMMAND_BLOCKS_WORK, false);
        world.setGameRule(GameRules.SPAWN_MOBS, false);
        world.setGameRule(GameRules.ADVANCE_TIME, false);
        world.setGameRule(GameRules.ADVANCE_WEATHER, false);
        world.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
        world.setGameRule(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0);
        world.setGameRule(GameRules.MOB_GRIEFING, false);
        world.setGameRule(GameRules.MOB_DROPS, false);
        world.setGameRule(GameRules.KEEP_INVENTORY, true);
        world.setGameRule(GameRules.IMMEDIATE_RESPAWN, true);
        world.setGameRule(GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
        world.setGameRule(GameRules.LOCATOR_BAR, true);
        world.setGameRule(GameRules.SPAWN_WANDERING_TRADERS, false);
        world.setGameRule(GameRules.SPAWN_PATROLS, false);
        world.setGameRule(GameRules.SPAWN_PHANTOMS, false);
    }

    private void prepare() {
        long start = System.nanoTime();
        Map<Material, BlockData> plainData = new HashMap<>();
        int replaced = 0;
        for (int cx = MIN_CX; cx <= MAX_CX; cx++) for (int cz = MIN_CZ; cz <= MAX_CZ; cz++) {
            Chunk chunk = world.getChunkAt(cx, cz);
            chunk.addPluginChunkTicket(plugin);
            BlockState[] blockEntities = chunk.getTileEntities();
            ChunkSnapshot snapshot = chunk.getChunkSnapshot(true, false, false);
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                int top = Math.min(255, snapshot.getHighestBlockYAt(x, z) + 1);
                for (int y = 40; y <= top; y++) {
                    Material type = snapshot.getBlockType(x, y, z);
                    if (type.isAir()) continue;
                    Material to = y == 255 ? Material.AIR : REPLACE.get(type);
                    if (to == null) continue;
                    BlockData data = plainData.computeIfAbsent(to, Material::createBlockData);
                    BlockData old = snapshot.getBlockData(x, y, z);
                    // Slabs and fences keep their shape
                    if (old.getAsString().contains("[") && !to.isAir()) data = Bukkit.createBlockData(old.getAsString().replace(type.getKey().toString(), to.getKey().toString()));
                    Block block = chunk.getBlock(x, y, z);
                    // Reading the state loads the pending block entity, so that it is removed properly
                    if (type == Material.COMMAND_BLOCK) block.getState();
                    block.setBlockData(data, false);
                    replaced++;
                }
            }
            for (BlockState state : blockEntities) {
                if (state instanceof Sign sign && !Layout.SHOP_SIGNS.containsKey(Pos.of(sign.getBlock())) && clickable(sign)) sign.getBlock().setType(Material.AIR, false);
            }
            for (Entity e : chunk.getEntities()) {
                boolean label = e instanceof ArmorStand stand && !stand.isVisible();
                if (label || e instanceof Item) e.remove();
                else if (!(e instanceof Player)) {
                    e.setInvulnerable(true);
                    e.setPersistent(true);
                }
            }
        }
        for (Monster m : Monster.values()) m.pedestals().forEach((trophy, pos) -> pos.block(world).setType(trophy.pedestal, false));
        plugin.getLogger().info("Arena ready: %d blocks adapted in %d ms".formatted(replaced, (System.nanoTime() - start) / 1_000_000));
    }

    private static boolean clickable(Sign sign) {
        for (Component line : sign.getSide(Side.FRONT).lines()) if (hasClick(line)) return true;
        return false;
    }

    private static boolean hasClick(Component c) {
        return c.clickEvent() != null || c.children().stream().anyMatch(ArenaWorld::hasClick);
    }

    /** Remembers the original state of a block before the first change. */
    public Block change(Pos pos) {
        Block block = pos.block(world);
        changed.computeIfAbsent(pos, p -> block.getState());
        return block;
    }

    public void remember(Pos pos, BlockState before) {
        changed.putIfAbsent(pos, before);
    }

    public void reset() {
        for (Entity e : world.getEntities()) {
            if (e.getPersistentDataContainer().has(Items.ID) || e instanceof Item || e instanceof org.bukkit.entity.Projectile || e instanceof org.bukkit.entity.ExperienceOrb) e.remove();
        }
        List.copyOf(changed.values()).reversed().forEach(state -> state.update(true, false));
        changed.clear();
        for (Pos pos : Layout.SHOP_CHESTS) if (pos.block(world).getState() instanceof Container c) c.getInventory().clear();
        if (Layout.BONUS_CHEST.block(world).getState() instanceof Container c) {
            var inv = c.getInventory();
            inv.clear();
            for (int slot : new int[] {0, 8, 18, 26}) inv.setItem(slot, ItemStack.of(Material.LAPIS_LAZULI, 5));
            for (int slot : new int[] {1, 7, 9, 17, 19, 25}) inv.setItem(slot, ItemStack.of(Material.ARROW));
            for (int slot : new int[] {12, 13, 14}) inv.setItem(slot, ItemStack.of(Material.EMERALD));
            for (int slot = 20; slot <= 24; slot++) inv.setItem(slot, ItemStack.of(Material.GOLD_NUGGET, 5));
            inv.setItem(4, ItemStack.of(Material.DIAMOND));
        }
    }

    private static final class VoidGenerator extends ChunkGenerator {}
}
