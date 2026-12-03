package com.extantape.bluemapmini.share;

import com.extantape.bluemapmini.BlueMapMiniPlugin;
import com.extantape.bluemapmini.api.CoordinateShareEvent;
import com.extantape.bluemapmini.config.HudConfig;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.logging.Level;

/**
 * Shares a player's coordinates with people they choose. Nothing is sent without the sender asking, and
 * players can turn receiving off. Other plugins can narrow or stop any share through {@link CoordinateShareEvent}.
 * <p>
 * In Posse's modes BlueMapMini asks Posse itself who the sender may reach, and leaves out anyone Posse has taken off
 * the sender's player list, before anyone is named, counted or sent anything (K997). If Posse can't be asked, nothing
 * is shared and nobody is named.
 */
public final class ShareService {
    public static final String SEND = "bluemapmini.share.send";
    public static final String RECEIVE = "bluemapmini.share.receive";

    static final String OFF_FOR_NOW = "Sharing coordinates is off on this server for now. An admin has been told why.";
    static final String NOT_HERE = "You can't share your coordinates where you are right now.";
    /** Said whatever share.audience is, since shares follow Posse whenever it's installed (K998). */
    static final String POSSE_UNAVAILABLE = "Coordinate sharing is off: Posse's reach check couldn't be used. "
            + "Check that Posse is running and up to date.";
    /** Shown when Posse has no circles set up. Names nobody (K998). */
    static final String NO_CIRCLES = "Sharing coordinates is off on this server until player circles are set up.";
    static final String NO_CIRCLES_LOG = "Coordinate sharing is off: Posse is installed and has no circles set up, so "
            + "nobody may share. Set up circles in Posse to turn sharing on.";
    static final String OLD_POSSE = "Coordinate sharing is off: this Posse can't say whether circles are set up. "
            + "Update Posse to 0.12.0 or newer.";
    static final long WARN_EVERY_MILLIS = 60_000;

    private final BlueMapMiniPlugin plugin;
    /** When each player last shared. Kept across rejoins, so leaving can't skip the cooldown. */
    private final Map<UUID, Long> lastShare = new HashMap<>();
    private String lastWarning;
    private long warnedAt;

    public ShareService(BlueMapMiniPlugin plugin) {
        this.plugin = plugin;
    }

    private HudConfig.Share config() {
        return plugin.config().share();
    }

    /** A world's group: its name without a trailing {@code _nether} or {@code _the_end}, as chat plugins count it. */
    public static String worldGroup(String world) {
        if (world.endsWith("_nether")) return world.substring(0, world.length() - "_nether".length());
        if (world.endsWith("_the_end")) return world.substring(0, world.length() - "_the_end".length());
        return world;
    }

    /** Whether this audience follows Posse, so Posse's own check decides who may receive. */
    static boolean followsPosse(HudConfig.ShareAudience audience) {
        return audience == HudConfig.ShareAudience.POSSE || audience == HudConfig.ShareAudience.POSSE_WORLD_GROUP;
    }

    /**
     * Whether a player in {@code otherWorld} passes this audience's world rule from {@code senderWorld} (D254). Posse's
     * modes also need Posse's own check, applied in {@link #pick}; off offers nobody.
     */
    static boolean offered(HudConfig.ShareAudience audience, String senderWorld, String otherWorld) {
        return switch (audience) {
            case OFF -> false;
            case WORLD -> senderWorld.equals(otherWorld);
            case WORLD_GROUP, POSSE_WORLD_GROUP -> worldGroup(senderWorld).equals(worldGroup(otherWorld));
            case POSSE, SERVER -> true;
        };
    }

    /**
     * Who the sender may be offered, by name, in name order, for a share, the share dialog and tab completion. In
     * Posse's modes, and in every mode while Posse is installed, a player is offered only if they are on the sender's
     * player list and Posse says the sender may reach them, so a name Posse hides is never listed (K998 review). With
     * no Posse to ask, nobody is. Throws if a Posse call fails, so a broken Posse can never leave a player in.
     */
    static List<Player> pick(Player sender, Collection<? extends Player> online, HudConfig.ShareAudience audience,
                             boolean posseInstalled, Predicate<Player> receives, PosseShareLink.Reach posse) {
        boolean byPosse = narrowOnly(audience, posseInstalled);
        if (byPosse && (posse == null || posse == PosseShareLink.TOO_OLD)) return List.of();
        String here = sender.getWorld().getName();
        List<Player> result = new ArrayList<>();
        for (Player other : online) {
            if (other.equals(sender) || !sender.canSee(other)) continue;
            if (!offered(audience, here, other.getWorld().getName())) continue;
            // Posse hides names from Tab by unlisting, which leaves canSee true.
            if (byPosse && !sender.isListed(other)) continue;
            if (!receives.test(other)) continue;
            if (byPosse && !posse.mayReach(sender, other)) continue;
            result.add(other);
        }
        result.sort(Comparator.comparing(p -> p.getName().toLowerCase(Locale.ROOT)));
        return result;
    }

    /**
     * Why the sender can't share for a reason that has nothing to do with anyone else, or null. Covers everything but
     * the cooldown. {@code olderPosse} is {@link #posseGuard}'s answer. {@code posseInstalled} is whether a plugin
     * called Posse is installed, in any state: then Posse must be answering and have circles set up, whatever
     * share.audience says (K998, owner 2026-12-02: shares refuse when no circles are set up). {@code log} is told what
     * the admin should know.
     */
    static String refusal(HudConfig.ShareAudience audience, boolean maySend, String olderPosse,
                          boolean posseInstalled, PosseShareLink.Reach posse, Player sender, Consumer<String> log) {
        if (audience == HudConfig.ShareAudience.OFF) return "Sharing coordinates is turned off on this server.";
        if (!maySend) return "You can't share your coordinates here.";
        if (olderPosse != null) {
            log.accept(olderPosse);
            return OFF_FOR_NOW;
        }
        if (!followsPosse(audience) && !posseInstalled) return null;
        if (posse == null) {
            log.accept(POSSE_UNAVAILABLE);
            return OFF_FOR_NOW;
        }
        if (posse == PosseShareLink.TOO_OLD) {
            log.accept(OLD_POSSE);
            return OFF_FOR_NOW;
        }
        try {
            if (!posse.maySpeak(sender)) return NOT_HERE;
            if (!posse.circlesSetUp()) {
                log.accept(NO_CIRCLES_LOG);
                return NO_CIRCLES;
            }
            return null;
        } catch (RuntimeException e) {
            log.accept(POSSE_UNAVAILABLE);
            return OFF_FOR_NOW;
        }
    }

    /** What a sender may do right now: a refusal to show them, or who they may share with (possibly nobody). */
    public record Offer(String refusal, List<Player> players) {
        static Offer refused(String why) {
            return new Offer(why, List.of());
        }
    }

    /**
     * Everything a share, the share dialog and tab completion need, worked out in one place. A refusal names nobody,
     * and is decided before anyone is looked at. Main thread.
     */
    public Offer offer(Player sender) {
        HudConfig.ShareAudience audience = config().audience();
        boolean posseInstalled = posseInstalled();
        PosseShareLink.Reach posse = followsPosse(audience) || posseInstalled
                ? PosseShareLink.find(plugin.getServer().getPluginManager(), plugin.getServer().getServicesManager())
                : null;
        String why = refusal(audience, com.extantape.bluemapmini.Perms.has(sender, SEND), olderPosse(audience),
                posseInstalled, posse, sender, this::warn);
        if (why != null) return Offer.refused(why);
        String wait = cooldown(sender);
        if (wait != null) return Offer.refused(wait);
        try {
            return new Offer(null, pick(sender, Bukkit.getOnlinePlayers(), audience, posseInstalled, this::receives, posse));
        } catch (RuntimeException e) {
            warn(POSSE_UNAVAILABLE);
            return Offer.refused(OFF_FOR_NOW);
        }
    }

    /**
     * Whether Posse is installed, in any state, a jar that failed to load included (K998 review). If that can't be
     * worked out, it counts as installed.
     */
    private boolean posseInstalled() {
        try {
            return plugin.posse().installed();
        } catch (RuntimeException e) {
            return true;
        }
    }

    private boolean receives(Player other) {
        return com.extantape.bluemapmini.Perms.has(other, RECEIVE) && plugin.hud().session(other).settings().receiveShares;
    }

    private String cooldown(Player sender) {
        Long last = lastShare.get(sender.getUniqueId());
        long wait = last == null ? 0 : last + config().cooldownSeconds() * 1000L - System.currentTimeMillis();
        if (wait <= 0) return null;
        long seconds = (wait + 999) / 1000;
        return "You can share again in " + seconds + (seconds == 1 ? " second." : " seconds.");
    }

    /** Admin warnings, at most once a minute unless the reason changes, since tab completion asks often. */
    private void warn(String message) {
        long now = System.currentTimeMillis();
        if (message.equals(lastWarning) && now - warnedAt < WARN_EVERY_MILLIS) return;
        lastWarning = message;
        warnedAt = now;
        plugin.getLogger().warning(message);
    }

    /**
     * The one answer for every name that can't get a share: offline, hidden, unlisted by Posse, out of reach, or not
     * taking shares. It echoes the names as typed, so it says nothing about who is online.
     */
    static String notSent(List<String> names) {
        return "Not sent to " + String.join(", ", names) + ": "
                + (names.size() == 1 ? "they're offline or can't" : "each is offline or can't")
                + " get your coordinates right now.";
    }

    /** The players the typed names match among those offered, and the names that matched nobody, as typed. */
    record Named(List<Player> found, List<String> unmatched) {}

    /** Matches names separated by spaces or commas, in any case, against the players offered and nobody else. */
    static Named match(String typed, List<Player> offered) {
        List<Player> found = new ArrayList<>();
        List<String> unmatched = new ArrayList<>();
        for (String name : typed.split("[\\s,]+")) {
            if (name.isEmpty()) continue;
            Player player = null;
            for (Player other : offered) if (other.getName().equalsIgnoreCase(name)) player = other;
            if (player == null) {
                if (!unmatched.contains(name)) unmatched.add(name);
            } else if (!found.contains(player)) found.add(player);
        }
        return new Named(found, unmatched);
    }

    /** /hud share with names: refused before any name is looked at, then the same answer for every name that can't get it. */
    public void shareWith(Player sender, String typed) {
        if (meansEveryone(typed)) {
            share(sender, null);
            return;
        }
        Offer offer = offer(sender);
        if (offer.refusal() != null) {
            sender.sendMessage(Component.text(offer.refusal(), NamedTextColor.RED));
            return;
        }
        Named named = match(typed, offer.players());
        if (named.found().isEmpty()) {
            sender.sendMessage(Component.text(named.unmatched().isEmpty() ? "Name who to send your coordinates to."
                    : notSent(named.unmatched()), NamedTextColor.YELLOW));
            return;
        }
        send(sender, offer, named.found(), named.unmatched());
    }

    /** Whether {@code /hud share <typed>} means everyone the sender can share with. */
    static boolean meansEveryone(String typed) {
        return typed != null && typed.strip().equalsIgnoreCase("everyone");
    }

    /**
     * Shares the sender's current coordinates with {@code chosen}, or with everyone they can share with when
     * {@code chosen} is null. Tells the sender exactly who received them. Must run on the main thread.
     */
    public void share(Player sender, Collection<Player> chosen) {
        Offer offer = offer(sender);
        if (offer.refusal() != null) {
            sender.sendMessage(Component.text(offer.refusal(), NamedTextColor.RED));
            return;
        }
        send(sender, offer, chosen, List.of());
    }

    private void send(Player sender, Offer offer, Collection<Player> chosen, List<String> unmatched) {
        List<Player> offered = offer.players();
        Set<Player> recipients = new LinkedHashSet<>();
        List<String> notSent = new ArrayList<>(unmatched);
        if (chosen == null) {
            recipients.addAll(offered);
        } else {
            for (Player player : chosen) {
                if (offered.contains(player)) recipients.add(player);
                else if (!player.equals(sender)) notSent.add(player.getName());
            }
        }
        if (recipients.isEmpty()) {
            sender.sendMessage(Component.text(chosen == null || notSent.isEmpty()
                    ? "There's nobody you can share your coordinates with right now."
                    : notSent(notSent), NamedTextColor.YELLOW));
            return;
        }

        Location at = sender.getLocation();
        World world = at.getWorld();
        int x = at.getBlockX(), y = at.getBlockY(), z = at.getBlockZ();
        // The event's set may be changed by other plugins, so remember who was offered first.
        List<Player> offeredToEvent = new ArrayList<>(recipients);
        CoordinateShareEvent event = new CoordinateShareEvent(sender, world, x, y, z, recipients);
        List<Player> received = afterEvent(sender, offeredToEvent, event, Bukkit.getPluginManager()::callEvent,
                narrowOnly(config().audience(), posseInstalled()),
                e -> plugin.getLogger().log(Level.WARNING, "A share was stopped because the share event failed", e));
        if (received == null) {
            sender.sendMessage(Component.text("Your coordinates weren't sent.", NamedTextColor.YELLOW));
            return;
        }
        for (Player player : offeredToEvent) {
            if (!received.contains(player)) notSent.add(player.getName());
        }
        if (received.isEmpty()) {
            sender.sendMessage(Component.text("Nobody could receive your coordinates.", NamedTextColor.YELLOW));
            return;
        }

        String coords = x + " " + y + " " + z;
        Component message = Component.text(sender.getName(), NamedTextColor.AQUA)
                .append(Component.text(" shared where they are: ", NamedTextColor.GRAY))
                .append(Component.text(coords, NamedTextColor.WHITE)
                        .clickEvent(ClickEvent.copyToClipboard(coords))
                        .hoverEvent(HoverEvent.showText(Component.text("Click to copy"))))
                .append(Component.text(" in " + place(world), NamedTextColor.GRAY));
        for (Player player : received) player.sendMessage(message);

        lastShare.put(sender.getUniqueId(), System.currentTimeMillis());
        List<String> names = received.stream().map(Player::getName).toList();
        sender.sendMessage(Component.text("Sent your coordinates (" + coords + ") to " + names.size()
                + (names.size() == 1 ? " player: " : " players: ") + String.join(", ", names) + ".", NamedTextColor.GRAY));
        if (!notSent.isEmpty()) sender.sendMessage(Component.text(notSent(notSent), NamedTextColor.YELLOW));
        if (config().log()) {
            plugin.getLogger().info(sender.getName() + " shared " + coords + " in " + world.getName() + " with " + String.join(", ", names));
        }
    }

    /**
     * Fires the share event and returns who gets the coordinates, or null to send nothing: the event was cancelled, or
     * firing it failed. With {@code narrowOnly}, as in Posse's modes, a listener can only remove people: anyone it
     * added who wasn't offered is dropped.
     */
    static List<Player> afterEvent(Player sender, List<Player> offered, CoordinateShareEvent event,
                                   Consumer<CoordinateShareEvent> fire, boolean narrowOnly, Consumer<RuntimeException> failed) {
        try {
            fire.accept(event);
        } catch (RuntimeException e) {
            failed.accept(e);
            return null;
        }
        if (event.isCancelled()) return null;
        List<Player> received = new ArrayList<>();
        for (Player player : event.getRecipients()) {
            if (player == null || player.equals(sender) || received.contains(player)) continue;
            if (narrowOnly && !offered.contains(player)) continue;
            if (player.isOnline()) received.add(player);
        }
        return received;
    }

    /**
     * Whether Posse has the last word on who receives a share: in Posse's modes, and in every mode while Posse is
     * installed. Then a share event listener can only remove recipients, never add one Posse didn't approve.
     */
    static boolean narrowOnly(HudConfig.ShareAudience audience, boolean posseInstalled) {
        return followsPosse(audience) || posseInstalled;
    }

    /** Where the coordinates are, by dimension, so world names that might mean something private aren't shown. */
    private static String place(World world) {
        return switch (world.getEnvironment()) {
            case NORMAL -> "the Overworld";
            case NETHER -> "the Nether";
            case THE_END -> "the End";
            default -> world.getName();
        };
    }

    /**
     * In Posse's modes, shares follow Posse's player groups, so they're off (fail closed) unless Posse 0.11.0 or newer
     * is running. In every mode, a Posse older than 0.11.0 turns sharing off, because it listens for a share event
     * BlueMapMini doesn't send and would let shares skip its groups. The version is null when Posse isn't running.
     * Returns why sharing is off, or null.
     */
    public static String posseGuard(HudConfig.ShareAudience audience, String version) {
        boolean needsPosse = followsPosse(audience);
        if (version == null && !needsPosse) return null;
        if (version == null) return "Coordinate sharing is off: share.audience follows Posse's player groups, and Posse isn't running. Install Posse 0.11.0 or newer, or pick another share.audience.";
        String[] p = version.split("[.-]");
        try {
            int major = Integer.parseInt(p[0]), minor = p.length > 1 ? Integer.parseInt(p[1]) : 0;
            if (major > 0 || minor >= 11) return null;
        } catch (NumberFormatException e) {
            // Unreadable version: treat it as too old.
        }
        return "Coordinate sharing is off because Posse " + version + " can't see BlueMapMini's shares, so they'd skip its player groups. Update Posse to 0.11.0 or newer.";
    }

    private String olderPosse(HudConfig.ShareAudience audience) {
        org.bukkit.plugin.Plugin posse = plugin.getServer().getPluginManager().getPlugin("Posse");
        boolean on = posse != null && posse.isEnabled();
        return posseGuard(audience, on ? posse.getPluginMeta().getVersion() : null);
    }
}
