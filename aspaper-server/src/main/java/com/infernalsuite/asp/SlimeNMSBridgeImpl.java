package com.infernalsuite.asp;

import com.infernalsuite.asp.api.SlimeDataConverter;
import com.infernalsuite.asp.api.SlimeNMSBridge;
import com.infernalsuite.asp.api.world.SlimeWorld;
import com.infernalsuite.asp.api.world.SlimeWorldInstance;
import com.infernalsuite.asp.api.world.properties.SlimeProperties;
import com.infernalsuite.asp.data.DFUConverter;
import com.infernalsuite.asp.data.SimpleDataFixerConverter;
import com.infernalsuite.asp.level.SlimeBootstrap;
import com.infernalsuite.asp.level.SlimeInMemoryWorld;
import com.infernalsuite.asp.level.SlimeLevelInstance;
import com.mojang.serialization.Lifecycle;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.dedicated.DedicatedServerProperties;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.storage.CommandStorage;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.minecraft.world.level.storage.SavedDataStorage;
import org.apache.logging.log4j.LogManager;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.persistence.CraftPersistentDataContainer;
import org.bukkit.craftbukkit.persistence.CraftPersistentDataTypeRegistry;
import org.bukkit.craftbukkit.util.CraftNamespacedKey;
import org.bukkit.persistence.PersistentDataContainer;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.Locale;

public class SlimeNMSBridgeImpl implements SlimeNMSBridge {

    public static final CraftPersistentDataTypeRegistry PERSISTENT_DATA_TYPE_REGISTRY = new CraftPersistentDataTypeRegistry();
    private static final SlimeDataConverter DATA_FIXER_CONVERTER;

    static {
        if(Boolean.getBoolean("asp.force-dfu") || !SimpleDataFixerConverter.SUPPORTED_RIGHT_NOW) {
            LogManager.getLogger().info("Using the experimental DFU Converter as DataConverter is either not supported for this version yet or was explicitly disabled.");
            DATA_FIXER_CONVERTER = new DFUConverter();
        } else {
            DATA_FIXER_CONVERTER = new SimpleDataFixerConverter();
        }
    }

    private SlimeWorld defaultWorld;
    private SlimeWorld defaultNetherWorld;
    private SlimeWorld defaultEndWorld;

    public static SlimeNMSBridgeImpl instance() {
        return (SlimeNMSBridgeImpl) SlimeNMSBridge.instance();
    }

    @Override
    public void extractCraftPDC(PersistentDataContainer source, CompoundBinaryTag.Builder builder) {
        if (source instanceof CraftPersistentDataContainer craftPDC) {
            craftPDC.getRaw().forEach((key, nmsTag) -> builder.put(key, Converter.convertTag(nmsTag)));
        } else {
            throw new IllegalArgumentException("PersistentDataContainer is not a CraftPersistentDataContainer");
        }
    }

    @Override
    public SlimeDataConverter getSlimeDataConverter() {
        return DATA_FIXER_CONVERTER;
    }

    @Override
    public boolean loadOverworldOverride() {
        if (defaultWorld == null) {
            return false;
        }

        // See MinecraftServer loading logic
        // Some stuff is needed when loading overworld world
        SlimeLevelInstance instance = ((SlimeInMemoryWorld) this.loadInstance(defaultWorld, Level.OVERWORLD)).getInstance();
        SavedDataStorage worldpersistentdata = instance.getDataStorage();
        instance.getCraftServer().scoreboardManager = new org.bukkit.craftbukkit.scoreboard.CraftScoreboardManager(instance.getServer(), instance.getScoreboard());
        instance.getServer().commandStorage = new CommandStorage(worldpersistentdata);

        return true;
    }

    @Override
    public boolean loadNetherOverride() {
        if (defaultNetherWorld == null) {
            return false;
        }

        this.loadInstance(defaultNetherWorld, Level.NETHER);

        return true;
    }

    @Override
    public boolean loadEndOverride() {
        if (defaultEndWorld == null) {
            return false;
        }

        this.loadInstance(defaultEndWorld, Level.END);

        return true;
    }

    /**
     * Sets the default worlds for the server.<br>
     * <b>NOTE: These worlds should be unloaded!</b>
     * @param normalWorld The default overworld
     * @param netherWorld The default nether
     * @param endWorld The default end
     */
    @Override
    public void setDefaultWorlds(SlimeWorld normalWorld, SlimeWorld netherWorld, SlimeWorld endWorld) {
        if (normalWorld != null) {
            normalWorld.getPropertyMap().setValue(SlimeProperties.ENVIRONMENT, World.Environment.NORMAL.toString().toLowerCase());
            defaultWorld = normalWorld;
        }

        if (netherWorld != null) {
            netherWorld.getPropertyMap().setValue(SlimeProperties.ENVIRONMENT, World.Environment.NETHER.toString().toLowerCase());
            defaultNetherWorld = netherWorld;
        }

        if (endWorld != null) {
            endWorld.getPropertyMap().setValue(SlimeProperties.ENVIRONMENT, World.Environment.THE_END.toString().toLowerCase());
            defaultEndWorld = endWorld;
        }

    }

    @Override
    public SlimeWorldInstance loadInstance(SlimeWorld slimeWorld) {
        return this.loadInstance(slimeWorld, null);
    }

    public SlimeWorldInstance loadInstance(SlimeWorld slimeWorld, @Nullable ResourceKey<Level> dimensionOverride) {
        String worldName = slimeWorld.getName();

        if (Bukkit.getWorld(worldName) != null) {
            throw new IllegalArgumentException("World " + worldName + " already exists! Maybe it's an outdated SlimeWorld object?");
        }

        SlimeLevelInstance server = createCustomWorld(slimeWorld, dimensionOverride);
        registerWorld(server);
        return server.getSlimeInstance();
    }

    @Override
    public SlimeWorldInstance getInstance(World world) {
        CraftWorld craftWorld = (CraftWorld) world;

        if (!(craftWorld.getHandle() instanceof SlimeLevelInstance worldServer)) {
            return null;
        }

        return worldServer.getSlimeInstance();
    }


    @Override
    public int getCurrentVersion() {
        return SharedConstants.getCurrentVersion().dataVersion().version();
    }

    public void registerWorld(SlimeLevelInstance server) {
        MinecraftServer mcServer = MinecraftServer.getServer();
        mcServer.initWorld(server, null);

        mcServer.addLevel(server);
    }

    private SlimeLevelInstance createCustomWorld(SlimeWorld world, @Nullable ResourceKey<Level> dimensionOverride) {
        SlimeBootstrap bootstrap = new SlimeBootstrap(world);
        Key key = world.getKey();

        PrimaryLevelData worldDataServer = createWorldData(world);
        World.Environment environment = getEnvironment(world);
        ResourceKey<LevelStem> dimension = switch (environment) {
            case NORMAL -> LevelStem.OVERWORLD;
            case NETHER -> LevelStem.NETHER;
            case THE_END -> LevelStem.END;
            default -> throw new IllegalArgumentException("Unknown dimension supplied");
        };

        ResourceKey<Level> worldKey = dimensionOverride == null ? ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath(key.namespace(), key.value())) : dimensionOverride;
        LevelStem stem = MinecraftServer.getServer().registries().compositeAccess().lookupOrThrow(Registries.LEVEL_STEM).get(dimension).orElseThrow().value();

        SlimeLevelInstance level;

        try {
            level = new SlimeLevelInstance(bootstrap, worldDataServer, worldKey, dimension, stem, environment);
        } catch (IOException ex) {
            throw new RuntimeException(ex); // TODO do something better with this?
        }

        return level;
    }

    private World.Environment getEnvironment(SlimeWorld world) {
        return World.Environment.valueOf(world.getPropertyMap().getValue(SlimeProperties.ENVIRONMENT).toUpperCase());
    }

    private PrimaryLevelData createWorldData(SlimeWorld world) {
        MinecraftServer mcServer = MinecraftServer.getServer();
        DedicatedServerProperties serverProps = ((DedicatedServer) mcServer).getProperties();
        String worldName = world.getName();

        LevelSettings worldsettings = new LevelSettings(worldName, serverProps.gameMode.get(), new LevelSettings.DifficultySettings(
                serverProps.difficulty.get(), serverProps.hardcore, false
        ), true, mcServer.worldLoaderContext.dataConfiguration());

        PrimaryLevelData data = new PrimaryLevelData(worldsettings, PrimaryLevelData.SpecialWorldProperty.FLAT, Lifecycle.stable());
        data.checkName(worldName);
        data.setModdedInfo(mcServer.getServerModName(), mcServer.getModdedStatus().shouldReportAsModified());
        data.setInitialized(true);

        return data;
    }

}
