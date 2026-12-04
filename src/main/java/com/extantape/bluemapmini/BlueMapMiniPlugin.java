package com.extantape.bluemapmini;

import com.extantape.bluemapmini.command.HudCommands;
import com.extantape.bluemapmini.config.DotRule;
import com.extantape.bluemapmini.config.HudConfig;
import com.extantape.bluemapmini.hud.FrameBuilder;
import com.extantape.bluemapmini.hud.HudManager;
import com.extantape.bluemapmini.hud.HudSession;
import com.extantape.bluemapmini.hud.PlayerDots;
import com.extantape.bluemapmini.markers.MarkerService;
import com.extantape.bluemapmini.pack.PackBuilder;
import com.extantape.bluemapmini.pack.PackService;
import com.extantape.bluemapmini.render.HudFonts;
import com.extantape.bluemapmini.render.IconSet;
import com.extantape.bluemapmini.render.MapComposer;
import com.extantape.bluemapmini.share.ShareMenu;
import com.extantape.bluemapmini.share.ShareService;
import com.extantape.bluemapmini.theme.Theme;
import com.extantape.bluemapmini.theme.ThemeSet;
import com.extantape.bluemapmini.tiles.FileTileSource;
import com.extantape.bluemapmini.tiles.GridCache;
import com.extantape.bluemapmini.tiles.HttpTileSource;
import com.extantape.bluemapmini.tiles.TileSource;
import com.extantape.bluemapmini.tiles.TileStore;
import de.bluecolored.bluemap.api.BlueMapAPI;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.plugin.java.JavaPlugin;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;
import java.util.logging.Level;

public final class BlueMapMiniPlugin extends JavaPlugin implements Listener {
    /** Runs after other plugins, so the command name chains can see what they took. */
    private static final int COMMANDS_PRIORITY = 1000;
    private static final long PACK_SEND_DELAY_TICKS = 20;
    private static final int LOOK_DOWN_PITCH = 80;

    private HudConfig config;
    private DotRule dotRule;
    private PackService packs;
    private HudManager hud;
    private GridCache grid;
    private HudFonts fonts;
    private IconSet icons;
    private ShareService shares;
    private PossePresence posse;
    private ShareMenu shareMenu;
    private final Consumer<BlueMapAPI> onBlueMapEnable = api -> Bukkit.getScheduler().runTask(this, () -> startRendering(api));
    private final Consumer<BlueMapAPI> onBlueMapDisable = api -> Bukkit.getScheduler().runTask(this, this::stopRendering);

    @Override
    public void onEnable() {
        java.nio.file.Path folder = getDataFolder().toPath();
        saveDefaultConfig();
        config = HudConfig.from(getConfig());
        packs = new PackService(this, getDataFolder().toPath().resolve("pack"));
        posse = new PossePresence(() -> {
            org.bukkit.plugin.Plugin found = getServer().getPluginManager().getPlugin("Posse");
            return found == null ? null : found.isEnabled();
        }, getServer().getPluginsFolder().toPath());
        hud = new HudManager(this, packs, posse);
        readDotRule();
        shares = new ShareService(this);
        shareMenu = new ShareMenu(this, shares);
        rebuildPack();
        stopRendering();

        getServer().getPluginManager().registerEvents(this, this);
        HudCommands commands = new HudCommands(this);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS.newHandler(event ->
                commands.register(event.registrar(), config)).priority(COMMANDS_PRIORITY));

        BlueMapAPI.onEnable(onBlueMapEnable);
        BlueMapAPI.onDisable(onBlueMapDisable);

        // Covers /reload and plugin managers: players already online need a session and the pack.
        for (Player player : Bukkit.getOnlinePlayers()) setUpPlayer(player);
    }

    @Override
    public void onDisable() {
        BlueMapAPI.unregisterListener(onBlueMapEnable);
        BlueMapAPI.unregisterListener(onBlueMapDisable);
        if (hud != null) hud.close();
        if (grid != null) grid.close();
        if (packs != null) packs.close();
    }

    public HudConfig config() { return config; }
    public HudManager hud() { return hud; }
    public ShareService shares() { return shares; }
    public PossePresence posse() { return posse; }
    public ShareMenu shareMenu() { return shareMenu; }
    public PackService packs() { return packs; }

    /** Re-reads config.yml. Players get the pack again only if its contents changed. */
    public void reload() {
        reloadConfig();
        posse.rescan();
        readDotRule();
        config = HudConfig.from(getConfig());
        logShareAudience();
        logDotAudience();
        boolean changed = rebuildPack();
        stopRendering();
        BlueMapAPI.getInstance().ifPresent(this::startRendering);
        if (changed) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (!hud.isBedrock(player)) packs.send(player);
            }
        }
    }

    /** The themes in the current pack. */
    public ThemeSet themes() {
        return fonts.themes;
    }

        public String debugLine() {
        String tiles = grid == null ? "BlueMap unavailable" : grid.cachedChunks() + " chunks and " + grid.cachedTiles() + " tiles cached";
        return tiles + "; " + hud.debugLine() + "; pack " + packs.sha1() + ", public-url " + packs.publicUrlStatus();
    }

    /** What /map, /map zoom and Sneak + F say while the fullscreen map is off (D464). */
    public static final String FULLSCREEN_OFF = "The fullscreen map is switched off on this server.";

    /** Whether the fullscreen map is off, after telling the player so in one plain line. */
    public boolean refuseIfFullscreenOff(Player player) {
        if (config.fullscreen().enabled()) return false;
        player.sendMessage(Component.text(FULLSCREEN_OFF, NamedTextColor.GRAY));
        return true;
    }

    public void toggleFullscreen(Player player) {
        if (refuseIfFullscreenOff(player)) return;
        HudSession session = hud.session(player);
        boolean open = !session.fullscreen();
        hud.setFullscreen(player, session, open);
        if (open) {
            explainIfNoMap(player);
            explainIfNoDots(player);
        }
    }

    /** Says why there are no player dots, when it's because Posse can't be asked or has no circles. Names nobody. */
    public void explainIfNoDots(Player player) {
        if (!hud.session(player).settings().showPlayers || !Perms.has(player, "bluemapmini.seeplayers")) return;
        if (hud.dots().offForWantOfPosse()) {
            player.sendMessage(Component.text("Other players aren't shown on the map right now, because the server's player group rules aren't answering.", NamedTextColor.YELLOW));
        } else if (hud.dots().offForNoCircles(player)) {
            player.sendMessage(Component.text("Other players aren't shown on the map, because this server hasn't set up player circles.", NamedTextColor.YELLOW));
        }
    }

    /** Says why nothing appeared, because otherwise a missing map looks like a broken command. */
    public void explainIfNoMap(Player player) {
        if (hud.mapFor(player.getWorld()).isEmpty()) {
            player.sendMessage(Component.text(BlueMapAPI.getInstance().isPresent()
                    ? "BlueMap has no map for this world, so there's nothing to show here."
                    : "BlueMap isn't ready yet, so there's no map to show.", NamedTextColor.YELLOW));
        } else {
            explainIfNoPack(player);
        }
    }

    /**
     * For the minimap (/hud on, /hud mode map): where BlueMap has no map, map mode shows the coordinate line instead,
     * so say that rather than leave the player wondering where the minimap went.
     */
    public void explainMinimapIfNoMap(Player player, boolean showCoords) {
        if (!hud.mapFor(player.getWorld()).isEmpty()) {
            explainIfNoPack(player);
            return;
        }
        String why = BlueMapAPI.getInstance().isPresent() ? "BlueMap has no map for this world" : "BlueMap isn't ready yet";
        player.sendMessage(Component.text(showCoords
                ? why + ", so you'll see your coordinates here, and the minimap where there's a map."
                : why + ", and your coordinates are hidden, so nothing shows here. /hud show coords brings them back.", NamedTextColor.YELLOW));
        if (showCoords) explainIfNoPack(player);
    }

    /** Coordinates need the pack but not a map, so this is all that can stop them appearing. */
    public void explainIfNoPack(Player player) {
        if (!packs.ready(player)) {
            player.sendMessage(Component.text("Your client hasn't loaded the BlueMapMini resource pack yet.", NamedTextColor.YELLOW));
        }
    }

    /** Writes the player's view to a PNG, to compare with BlueMap's top-down view. */
    public void dumpView(Player player) {
        String mapId = hud.mapFor(player.getWorld());
        GridCache cache = grid;
        if (mapId.isEmpty() || cache == null) {
            player.sendMessage(Component.text("No BlueMap map for this world.", NamedTextColor.RED));
            return;
        }
        int bpc = hud.session(player).settings().zoom;
        int blockX = player.getLocation().getBlockX(), blockZ = player.getLocation().getBlockZ();
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            File file = new File(getDataFolder(), "debug-" + mapId + ".png");
            try {
                ImageIO.write(renderDump(cache, mapId, bpc, blockX, blockZ), "png", file);
                // A slow dump can finish after the plugin is disabled, and nothing can be scheduled then.
                if (isEnabled()) {
                    Bukkit.getScheduler().runTask(this, () -> player.sendMessage(Component.text("Wrote " + file.getPath(), NamedTextColor.GRAY)));
                }
            } catch (IOException e) {
                getLogger().log(Level.WARNING, "Could not write debug image", e);
            }
        });
    }

    private BufferedImage renderDump(GridCache cache, String mapId, int bpc, int blockX, int blockZ) {
        int side = 2 * GridCache.CHUNK_CELLS;
        int firstX = Math.floorDiv(blockX, bpc) - side / 2, firstZ = Math.floorDiv(blockZ, bpc) - side / 2;
        BufferedImage image = new BufferedImage(side, side, BufferedImage.TYPE_INT_ARGB);
        for (int z = 0; z < side; z++) {
            for (int x = 0; x < side; x++) {
                int cellX = firstX + x, cellZ = firstZ + z;
                GridCache.Chunk chunk = cache.loadNow(mapId, bpc, cellX >> GridCache.CHUNK_BITS, cellZ >> GridCache.CHUNK_BITS);
                int color = chunk == null ? GridCache.VOID : chunk.cell(cellX & GridCache.CHUNK_MASK, cellZ & GridCache.CHUNK_MASK);
                image.setRGB(x, z, color == GridCache.VOID ? 0 : 0xFF000000 | color);
            }
        }
        return image;
    }

    private boolean rebuildPack() {
        ThemeSet themes = ThemeSet.load(getDataFolder().toPath().resolve("themes"), config.hud().theme(), getLogger()::warning);
        fonts = new HudFonts(config, themes);
        if (fonts.sharpProblem != null) getLogger().warning(fonts.sharpProblem);
        int step = fonts.minimap.step();
        getLogger().info("Minimap: " + (fonts.minimapScale > 1 ? "sharp, " : "") + step + " GUI pixel" + (step == 1 ? "" : "s")
                + " per cell" + (fonts.minimapScale > 1 ? ", one block per cell from zoom 2." : ".")
                + " Fullscreen map: " + (config.fullscreen().enabled() ? "on." : "switched off."));
        getLogger().info("Themes: " + String.join(", ", themes.themes().stream().map(Theme::id).toList())
                + ". New players get " + themes.defaultTheme().id() + ".");
        Path iconFolder = getDataFolder().toPath().resolve("icons");
        try {
            Files.createDirectories(iconFolder);
            icons = new IconSet(iconFolder, getLogger());
            return packs.install(config.pack(), PackBuilder.build(config, fonts, icons));
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "Could not build or host the resource pack", e);
            return false;
        }
    }

    private void startRendering(BlueMapAPI api) {
        if (grid != null) grid.close();
        grid = new GridCache(new TileStore(tileSource(api)), config.tiles().cacheChunks(),
                config.tiles().refreshMinutes() * 60_000L, getLogger());
        MapComposer composer = new MapComposer(grid, config.hud().voidColor(), config.hud().colorStep());
        MarkerService markers = new MarkerService(config.markers());
        hud.configure(config, new FrameBuilder(config, fonts, icons.advances(), composer, markers), true);
        getLogger().info("Reading tiles from BlueMap " + api.getBlueMapVersion() + " using the " + config.tiles().source() + " source.");
    }

    /** Without BlueMap there are no tiles or markers, but the test pattern still works. */
    private void stopRendering() {
        hud.configure(config, new FrameBuilder(config, fonts, icons.advances(), null, new MarkerService(config.markers())), false);
        if (grid != null) {
            grid.close();
            grid = null;
        }
    }

    private TileSource tileSource(BlueMapAPI api) {
        if ("http".equals(config.tiles().source())) return new HttpTileSource(config.tiles().httpUrl());
        Path root = config.tiles().webRoot().isBlank()
                ? api.getWebApp().getWebRoot().resolve("maps")
                : Path.of(config.tiles().webRoot());
        return new FileTileSource(root);
    }

    private void setUpPlayer(Player player) {
        boolean bedrock = config.pack().bedrockExempt() && isBedrock(player);
        hud.join(player, bedrock);
        if (!bedrock) {
            // Sent after the server's own pack, so ours sits above it and its boss bar texture wins.
            Bukkit.getScheduler().runTaskLater(this, () -> {
                if (player.isOnline()) packs.send(player);
            }, PACK_SEND_DELAY_TICKS);
        }
    }

    /** Floodgate is optional, so it is reached by reflection rather than a compile-time dependency. */
    private boolean isBedrock(Player player) {
        if (!Bukkit.getPluginManager().isPluginEnabled("floodgate")) return false;
        try {
            Class<?> api = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
            Object instance = api.getMethod("getInstance").invoke(null);
            return (boolean) api.getMethod("isFloodgatePlayer", java.util.UUID.class).invoke(instance, player.getUniqueId());
        } catch (ReflectiveOperationException e) {
            getLogger().log(Level.FINE, "Could not query Floodgate", e);
            return false;
        }
    }

    /** Once every plugin has started, says who coordinates can be shared with, and warns about a bad setting. */
    @EventHandler
    public void onServerLoad(ServerLoadEvent event) {
        logShareAudience();
        logDotAudience();
    }

    /**
     * players.audience comes from the file itself: Bukkit answers a broken config.yml with the built-in defaults, and
     * the default there is the open one.
     */
    private void readDotRule() {
        dotRule = DotRule.read(getDataFolder().toPath().resolve("config.yml"));
        hud.dotAudience(dotRule.audience());
    }

    /** Says who can be a dot and why, in one line that names no player, and warns about a bad setting or a Posse that can't be asked. */
    private void logDotAudience() {
        if (dotRule.problem() != null) getLogger().warning(dotRule.problem());
        PlayerDots dots = hud.dots();
        String problem = posse.problem();
        if (problem != null) getLogger().warning(problem);
        getLogger().info(DotRule.startupLine(dotRule.audience(), posse.status(), dots.circlesSetUp()));
        dots.warnIfOff();
    }

    /** Says who coordinates can be shared with, and warns about a bad setting. Also run after a reload. */
    private void logShareAudience() {
        var share = config.share();
        if (share.audienceUnknown()) getLogger().warning("share.audience isn't one of off, posse, posse-world-group, world, world-group or server, so sharing is off.");
        getLogger().info("Coordinate sharing: " + switch (share.audience()) {
            case OFF -> "off.";
            case POSSE -> "to whoever Posse's player groups allow.";
            case POSSE_WORLD_GROUP -> "to players in the same world group whom Posse's player groups allow.";
            case WORLD -> "to players in the same world.";
            case WORLD_GROUP -> "to players in the same world, counting its Nether and End.";
            case SERVER -> "to anyone online.";
        });
    }

    /** A failed pack download gets another try when the player changes world. */
    @EventHandler
    public void onChangedWorld(PlayerChangedWorldEvent event) {
        if (!hud.isBedrock(event.getPlayer())) packs.retryIfFailed(event.getPlayer());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        setUpPlayer(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        hud.quit(event.getPlayer());
        packs.forget(event.getPlayer());
    }

    @EventHandler
    public void onPackStatus(PlayerResourcePackStatusEvent event) {
        packs.onStatus(event, hud.isBedrock(event.getPlayer()));
    }

    /** Sneak + F. The hand swap is cancelled only while sneaking, so normal F still works. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onSwapHands(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        if (!player.isSneaking() || hud.isBedrock(player)) return;
        HudSession session = hud.session(player);

        if (config.hud().quickHideGesture() && player.getLocation().getPitch() >= LOOK_DOWN_PITCH && com.extantape.bluemapmini.Perms.has(player, "bluemapmini.use")) {
            event.setCancelled(true);
            session.settings().enabled = !session.settings().enabled;
            hud.saveSettings(player, session);
            return;
        }
        // While the fullscreen map is off, the shortcut still answers, so players aren't left guessing (D464).
        if (config.fullscreen().sneakSwapToggle() && com.extantape.bluemapmini.Perms.has(player, "bluemapmini.fullscreen")) {
            event.setCancelled(true);
            toggleFullscreen(player);
        }
    }
}
