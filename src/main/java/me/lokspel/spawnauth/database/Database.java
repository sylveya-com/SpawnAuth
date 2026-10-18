package me.lokspel.spawnauth.database;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import me.lokspel.spawnauth.SpawnAuth;
import me.lokspel.spawnauth.database.connection.ConnectionProvider;
import me.lokspel.spawnauth.database.repository.SavedLocationRepository;
import me.whereareiam.attache.LibraryManager;
import org.bukkit.configuration.file.FileConfiguration;

import java.io.File;
import java.sql.DriverManager;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
public final class Database implements AutoCloseable {

    private final AutoCloseable dataSource;
    private final ConnectionProvider connectionProvider;
    private final ExecutorService executor;
    private final SavedLocationRepository savedLocationRepository;

    private Database(ConnectionProvider connectionProvider, AutoCloseable dataSource,
                     String tablePrefix, ExecutorService executor, boolean isSqlite) {
        this.connectionProvider = connectionProvider;
        this.dataSource = dataSource;
        this.executor = executor;
        this.savedLocationRepository = new SavedLocationRepository(connectionProvider, tablePrefix, executor, isSqlite);
    }

    public static Database forSQLite(SpawnAuth plugin, String tablePrefix) {
        String url = "jdbc:sqlite:" + new File(plugin.getDataFolder(), "SpawnAuth.db").getAbsolutePath();

        return new Database(
                () -> DriverManager.getConnection(url),
                null,
                tablePrefix,
                Executors.newSingleThreadExecutor(),
                true
        );
    }

    public static Database forMySQL(SpawnAuth plugin) {
        FileConfiguration config = plugin.getConfig();
        String url = "jdbc:mysql://" + config.getString("database.mysql.host", "localhost") + ":" + config.getInt("database.mysql.port", 3306)
                + "/" + config.getString("database.mysql.database", "spawnauth") + "?" + config.getString("database.mysql.url-parameters", "useSSL=false&allowPublicKeyRetrieval=true");

        HikariConfig hikariConfig = new HikariConfig();
        hikariConfig.setJdbcUrl(url);
        hikariConfig.setUsername(config.getString("database.mysql.user", "root"));
        hikariConfig.setPassword(config.getString("database.mysql.password", ""));
        hikariConfig.setMaximumPoolSize(config.getInt("database.pool.max-pool-size", 10));
        hikariConfig.setConnectionTimeout(config.getLong("database.pool.connection-timeout-ms", 30000));
        hikariConfig.setPoolName("spawnauth-mysql");

        HikariDataSource dataSource = new HikariDataSource(hikariConfig);

        return new Database(
                dataSource::getConnection,
                dataSource,
                config.getString("database.table-prefix", "spawnauth"),
                Executors.newFixedThreadPool(Math.max(config.getInt("database.pool.max-pool-size", 10), 1)),
                false
        );
    }

    public static Database create(LibraryManager libraryManager, SpawnAuth plugin, boolean cacheEnabled) {
        DatabaseType type = DatabaseType.fromString(plugin.getConfig().getString("database.type", "sqlite"));
        return switch (type) {
            case SQLITE -> {
                if (libraryManager != null) {
                    libraryManager.loadGroups("sqlite");
                }
                yield forSQLite(plugin, plugin.getConfig().getString("database.table-prefix", "spawnauth"));
            }
            case MYSQL -> {
                if (libraryManager != null) {
                    libraryManager.loadGroups("mysql");
                }
                yield forMySQL(plugin);
            }
            case NONE -> {
                if (!cacheEnabled) {
                    throw new IllegalStateException("Database type 'none' requires the in-memory cache to be enabled.");
                }
                yield null;
            }
        };
    }

    public SavedLocationRepository getSavedLocationRepository() {
        return savedLocationRepository;
    }

    @Override
    public void close() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            executor.shutdownNow();
        }

        if (dataSource != null) {
            try {
                dataSource.close();
            } catch (Exception exception) {
                // Ignore exception on close
            }
        }
        connectionProvider.close();
    }
}