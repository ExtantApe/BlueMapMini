package com.extantape.bluemapmini.hud;

import com.extantape.bluemapmini.config.DotRule;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Applies players.audience to the players who passed every other check for a dot. When Posse is installed, dots follow
 * Posse whatever the file says (K998). Under {@code posse}:
 * <ul>
 *   <li>With circles set up, a player stays only if Posse's circles-only check allows it: a shared circle, or
 *       posse.bypass. Being in the same world doesn't count.</li>
 *   <li>With no circles set up, or while Posse is paused, nobody gets a dot, except a viewer with posse.bypass, who
 *       still sees whoever Posse's circles check allows (everyone with no circles, nobody while paused).</li>
 *   <li>If Posse can't be found, is older than 0.12.0, or any call fails, the viewer gets no dots at all.</li>
 * </ul>
 * Main thread only.
 */
public final class PlayerDots {
    static final String BYPASS = "posse.bypass";
    static final String OFF_WARNING = "Player dots are off: players.audience follows Posse, and Posse isn't answering";
    static final String LACKS_WARNING = "Player dots are off: this Posse can't say whether circles are set up. "
            + "Update Posse to 0.12.0 or newer.";
    static final long WARN_EVERY_MILLIS = 60_000;

    private final Supplier<PosseCircles> posse;
    private final BooleanSupplier posseInstalled;
    private final Predicate<Player> bypass;
    private final Consumer<String> warn;
    private final LongSupplier clock;
    private long warnedAt;
    private boolean warned;
    private boolean lastCallFailed;
    private boolean saidItLacksTheCheck;
    /** What the file says. Starts strict, so nothing is shown unfiltered before the config has been read. */
    private DotRule.Audience audience = DotRule.Audience.POSSE;

    /**
     * @param posse          gives Posse's circle checks as they are right now, {@link PosseCircles#TOO_OLD} if the
     *                       installed Posse is too old, or null if Posse isn't there to ask
     * @param posseInstalled whether a plugin called Posse is installed, in any state. A failure counts as installed.
     * @param bypass         whether a viewer has posse.bypass
     */
    PlayerDots(Supplier<PosseCircles> posse, BooleanSupplier posseInstalled, Predicate<Player> bypass,
               Consumer<String> warn, LongSupplier clock) {
        this.posse = posse;
        this.posseInstalled = posseInstalled;
        this.bypass = bypass;
        this.warn = warn;
        this.clock = clock;
    }

    /** The real lookups: Posse through the server, and posse.bypass as a permission. */
    PlayerDots(Supplier<PosseCircles> posse, BooleanSupplier posseInstalled, Consumer<String> warn, LongSupplier clock) {
        this(posse, posseInstalled, viewer -> viewer.hasPermission(BYPASS), warn, clock);
    }

    /** Sets what the file says. */
    void audience(DotRule.Audience audience) {
        this.audience = audience;
    }

    /** What the file says. */
    public DotRule.Audience audience() {
        return audience;
    }

    /** Whether Posse is installed. If that can't be worked out, it counts as installed, so dots follow Posse. */
    public boolean posseInstalled() {
        try {
            return posseInstalled.getAsBoolean();
        } catch (RuntimeException | LinkageError e) {
            return true;
        }
    }

    /** Who may be a dot right now: {@code posse} whenever Posse is installed, whatever the file says. */
    public DotRule.Audience effective() {
        return DotRule.effective(audience, posseInstalled());
    }

    /** The candidates this viewer may see as dots. Posse is looked up again on every call. */
    List<Player> keep(Player viewer, List<Player> candidates) {
        if (effective() == DotRule.Audience.WORLD) return candidates;
        try {
            PosseCircles circles = posse.get();
            if (circles == null) return off();
            if (circles == PosseCircles.TOO_OLD) {
                warnLacking();
                return List.of();
            }
            if (candidates.isEmpty()) return List.of();
            // No circles means no dots, except for a viewer with posse.bypass (owner, 2026-12-02).
            if (!circles.circlesSetUp() && !bypass.test(viewer)) {
                lastCallFailed = false;
                return List.of();
            }
            List<Player> kept = new ArrayList<>(candidates.size());
            for (Player other : candidates) if (circles.inSharedCircle(viewer, other)) kept.add(other);
            lastCallFailed = false;
            return kept;
        } catch (RuntimeException | LinkageError e) {
            lastCallFailed = true;
            return off();
        }
    }

    /**
     * Whether dots are off because Posse is missing, too old or failing. No circles, or a paused Posse, still answers,
     * with a no, so it isn't counted here.
     */
    public boolean offForWantOfPosse() {
        if (effective() == DotRule.Audience.WORLD) return false;
        try {
            PosseCircles circles = posse.get();
            return circles == null || circles == PosseCircles.TOO_OLD || lastCallFailed;
        } catch (RuntimeException | LinkageError e) {
            return true;
        }
    }

    /**
     * Whether this viewer gets no dots because Posse has no circles set up (or is paused). False for a viewer with
     * posse.bypass, and when the reason is something else.
     */
    public boolean offForNoCircles(Player viewer) {
        if (effective() == DotRule.Audience.WORLD) return false;
        try {
            PosseCircles circles = posse.get();
            if (circles == null || circles == PosseCircles.TOO_OLD) return false;
            return !circles.circlesSetUp() && !bypass.test(viewer);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /**
     * Whether Posse says circles are set up. Null when that can't be asked: Posse missing, too old or failing, or
     * dots don't follow Posse.
     */
    public Boolean circlesSetUp() {
        if (effective() == DotRule.Audience.WORLD) return null;
        try {
            PosseCircles circles = posse.get();
            if (circles == null || circles == PosseCircles.TOO_OLD) return null;
            return circles.circlesSetUp();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /**
     * Logs the warning if dots are off for want of Posse, at most once a minute. A Posse too old to answer is reported
     * once.
     */
    public void warnIfOff() {
        if (!offForWantOfPosse()) return;
        if (lacksTheCheck()) warnLacking();
        else warnNow();
    }

    private boolean lacksTheCheck() {
        try {
            return posse.get() == PosseCircles.TOO_OLD;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    private void warnLacking() {
        if (saidItLacksTheCheck) return;
        saidItLacksTheCheck = true;
        warn.accept(LACKS_WARNING);
    }

    private List<Player> off() {
        warnNow();
        return List.of();
    }

    private void warnNow() {
        long now = clock.getAsLong();
        if (warned && now - warnedAt < WARN_EVERY_MILLIS) return;
        warned = true;
        warnedAt = now;
        warn.accept(OFF_WARNING);
    }
}
