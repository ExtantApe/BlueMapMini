package com.extantape.bluemapmini.hud;

import com.extantape.bluemapmini.config.DotRule;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Applies players.audience to the players who passed every other check for a dot. Under {@code posse} a player stays
 * only if Posse says the viewer may reach them. If Posse can't be found, or any call fails, the viewer gets no dots at
 * all. Main thread only.
 */
public final class PlayerDots {
    static final String OFF_WARNING = "Player dots are off: players.audience follows Posse, and Posse isn't answering";
    static final long WARN_EVERY_MILLIS = 60_000;

    private final Supplier<BiPredicate<Player, Player>> posse;
    private final Consumer<String> warn;
    private final LongSupplier clock;
    private long warnedAt;
    private boolean warned;
    private boolean lastCallFailed;
    /** Starts strict, so nothing is shown unfiltered before the config has been read. */
    private DotRule.Audience audience = DotRule.Audience.POSSE;

    /** @param posse gives Posse's reach check as it is right now, or null if Posse isn't there to ask */
    PlayerDots(Supplier<BiPredicate<Player, Player>> posse, Consumer<String> warn, LongSupplier clock) {
        this.posse = posse;
        this.warn = warn;
        this.clock = clock;
    }

    void audience(DotRule.Audience audience) {
        this.audience = audience;
    }

    public DotRule.Audience audience() {
        return audience;
    }

    /** The candidates this viewer may see as dots. Posse is looked up again on every call. */
    List<Player> keep(Player viewer, List<Player> candidates) {
        if (audience == DotRule.Audience.WORLD) return candidates;
        try {
            BiPredicate<Player, Player> reach = posse.get();
            if (reach == null) return off();
            List<Player> kept = new ArrayList<>(candidates.size());
            for (Player other : candidates) if (reach.test(viewer, other)) kept.add(other);
            if (!candidates.isEmpty()) lastCallFailed = false;
            return kept;
        } catch (RuntimeException | LinkageError e) {
            lastCallFailed = true;
            return off();
        }
    }

    /**
     * Whether dots are off because Posse is missing or failing. A paused Posse still answers, with a no for everyone,
     * so it isn't counted here.
     */
    public boolean offForWantOfPosse() {
        if (audience == DotRule.Audience.WORLD) return false;
        try {
            return posse.get() == null || lastCallFailed;
        } catch (RuntimeException | LinkageError e) {
            return true;
        }
    }

    /** Logs the warning if dots are off for want of Posse, at most once a minute. */
    public void warnIfOff() {
        if (offForWantOfPosse()) warnNow();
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
