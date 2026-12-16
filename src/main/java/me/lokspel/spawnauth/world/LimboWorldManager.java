package me.lokspel.spawnauth.world;

import me.lokspel.spawnauth.SpawnAuth;
import me.lokspel.spawnauth.helpers.GameHelper;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import me.lokspel.spawnauth.helpers.LogHelper;
import me.lokspel.spawnauth.util.ReflectionUtil;

public class LimboWorldManager {
    private final SpawnAuth plugin;
    private final GameHelper gameHelper;

    public LimboWorldManager(SpawnAuth plugin, GameHelper gameHelper) {
        this.plugin = plugin;
        this.gameHelper = gameHelper;
    }

    public World createLimboWorld() {
        requireWorld(plugin.getConfig().getString("worlds.overworld", "world"));
        return requireWorld(plugin.getConfig().getString("fixed.world", "limbo"));
    }

    private World requireWorld(String worldName) {
        if (worldName == null) return null;
        World world = plugin.getServer().getWorld(worldName);
        if (world != null) {
            return world;
        }

        if (!plugin.getConfig().getBoolean("fixed.create", false)) {
            LogHelper.LOGGER.warning(() -> "Limbo world '" + worldName + "' was not found. "
                    + "Create it manually or set limbo.create to true.");
            return null;
        }

        if (plugin.getFoliaLib().isFolia()) {
            LogHelper.LOGGER.severe("Automatic limbo world creation is not supported on Folia.");
            LogHelper.LOGGER.severe(() -> "Create '" + worldName + "' manually.");
            return null;
        }

        double spawnX = plugin.getConfig().getDouble("fixed.spawn.x", 7.5);
        double spawnY = plugin.getConfig().getDouble("fixed.spawn.y", 70);
        double spawnZ = plugin.getConfig().getDouble("fixed.spawn.z", 7.5);
        float spawnYaw = (float) plugin.getConfig().getDouble("fixed.spawn.yaw", 0);
        float spawnPitch = (float) plugin.getConfig().getDouble("fixed.spawn.pitch", 0);
        int platformRadius = plugin.getConfig().getInt("fixed.platform-radius", 1);
        int blockX = (int) Math.floor(spawnX);
        int blockY = (int) Math.floor(spawnY);
        int blockZ = (int) Math.floor(spawnZ);

        WorldCreator worldCreator = new WorldCreator(worldName);
        worldCreator.environment(World.Environment.NORMAL);
        worldCreator.generator(new VoidWorldGenerator(blockX, blockY - 1, blockZ, platformRadius));
        worldCreator.generateStructures(false);

        world = plugin.getServer().createWorld(worldCreator);
        if (world == null) {
            LogHelper.LOGGER.severe(() -> "The server returned null while creating the limbo world '" + worldName + "'.");
            return null;
        }

        Location spawnLocation = new Location(world, spawnX, spawnY, spawnZ, spawnYaw, spawnPitch);

        ReflectionUtil.setSpawnLocation(world, spawnLocation);
        LimboWorldConfigurator.configure(world);

        gameHelper.setAuthSpawnLocation(spawnLocation);
        return world;
    }
}
