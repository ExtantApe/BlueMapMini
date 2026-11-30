package com.extantape.bluemapmini.hud;

import com.extantape.bluemapmini.config.DotRule;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiPredicate;

import static org.junit.jupiter.api.Assertions.*;

/** players.audience: posse. A dot only when Posse allows it, and no dots at all on any doubt. */
class PlayerDotsTest {
    private final Player viewer = player("viewer");
    private final Player friend = player("friend");
    private final Player stranger = player("stranger");
    private final List<Player> nearby = List.of(friend, stranger);

    private final AtomicReference<BiPredicate<Player, Player>> posse = new AtomicReference<>();
    private final AtomicLong clock = new AtomicLong();
    private final List<String> log = new ArrayList<>();

    private static Player player(String name) {
        return Fakes.fake(Player.class, name, Map.of());
    }

    private PlayerDots dots(DotRule.Audience audience) {
        PlayerDots dots = new PlayerDots(posse::get, log::add, clock::get);
        dots.audience(audience);
        return dots;
    }

    @Test
    void aRefusedPlayerGetsNoDotAndAnAllowedOneDoes() {
        posse.set((from, to) -> from == viewer && to == friend);
        assertEquals(List.of(friend), dots(DotRule.Audience.POSSE).keep(viewer, nearby));
        assertTrue(log.isEmpty());
    }

    @Test
    void aPosseThatSaysNoToEveryoneAsItDoesWhilePausedLeavesNoDots() {
        posse.set((from, to) -> false);
        PlayerDots dots = dots(DotRule.Audience.POSSE);
        assertEquals(List.of(), dots.keep(viewer, nearby));
        assertFalse(dots.offForWantOfPosse(), "it answered, with a no");
    }

    @Test
    void aMissingPosseMeansNoDots() {
        PlayerDots dots = dots(DotRule.Audience.POSSE);
        assertEquals(List.of(), dots.keep(viewer, nearby));
        assertTrue(dots.offForWantOfPosse());
        assertEquals(List.of(PlayerDots.OFF_WARNING), log);
    }

    @Test
    void oneFailingCallDropsEveryDotIncludingOnesAlreadyAllowed() {
        List<Runnable> failures = List.of(
                () -> { throw new IllegalStateException("broken"); },
                () -> { throw new NoSuchMethodError("old jar"); });
        for (Runnable failure : failures) {
            posse.set((from, to) -> {
                if (to == stranger) failure.run();
                return true;
            });
            PlayerDots dots = dots(DotRule.Audience.POSSE);
            assertEquals(List.of(), dots.keep(viewer, nearby));
            assertTrue(dots.offForWantOfPosse());
        }
    }

    @Test
    void aFailingLookupMeansNoDots() {
        PlayerDots dots = new PlayerDots(() -> {
            throw new IllegalStateException("services manager");
        }, log::add, clock::get);
        dots.audience(DotRule.Audience.POSSE);
        assertEquals(List.of(), dots.keep(viewer, nearby));
        assertTrue(dots.offForWantOfPosse());
    }

    @Test
    void posseIsAskedAfreshEveryTimeSoDisablingItDropsTheDots() {
        PlayerDots dots = dots(DotRule.Audience.POSSE);
        posse.set((from, to) -> true);
        assertEquals(nearby, dots.keep(viewer, nearby));
        posse.set(null);
        assertEquals(List.of(), dots.keep(viewer, nearby));
        posse.set((from, to) -> true);
        assertEquals(nearby, dots.keep(viewer, nearby));
        assertFalse(dots.offForWantOfPosse());
    }

    @Test
    void aFailureIsRememberedUntilACallWorks() {
        PlayerDots dots = dots(DotRule.Audience.POSSE);
        posse.set((from, to) -> {
            throw new IllegalStateException("broken");
        });
        dots.keep(viewer, nearby);
        posse.set((from, to) -> true);
        dots.keep(viewer, List.of());
        assertTrue(dots.offForWantOfPosse(), "nobody was nearby, so nothing was asked");
        dots.keep(viewer, nearby);
        assertFalse(dots.offForWantOfPosse());
    }

    @Test
    void theWarningIsLoggedOnceAMinute() {
        PlayerDots dots = dots(DotRule.Audience.POSSE);
        for (long at : new long[] {0, 1_000, 59_999}) {
            clock.set(at);
            dots.keep(viewer, nearby);
            dots.warnIfOff();
        }
        assertEquals(1, log.size());
        clock.set(60_000);
        dots.keep(viewer, nearby);
        assertEquals(2, log.size());
    }

    @Test
    void aPosseWithoutTheCirclesCheckMeansNoDotsAndIsSaidOnceWithNoNames() {
        posse.set(PlayerDots.NO_CIRCLES_CHECK);
        PlayerDots dots = dots(DotRule.Audience.POSSE);
        for (long at : new long[] {0, 60_000, 600_000}) {
            clock.set(at);
            assertEquals(List.of(), dots.keep(viewer, nearby));
            dots.warnIfOff();
        }
        assertTrue(dots.offForWantOfPosse(), "so the player is told why");
        assertEquals(List.of(PlayerDots.LACKS_WARNING), log);
        for (String name : new String[] {"viewer", "friend", "stranger"}) assertFalse(log.getFirst().contains(name));
    }

    @Test
    void worldLeavesTheListAloneAndNeverAsksPosse() {
        PlayerDots dots = new PlayerDots(() -> fail("Posse was asked"), log::add, clock::get);
        dots.audience(DotRule.Audience.WORLD);
        assertEquals(nearby, dots.keep(viewer, nearby));
        assertFalse(dots.offForWantOfPosse());
        assertTrue(log.isEmpty());
    }

    @Test
    void beforeTheConfigIsReadTheRuleIsPosse() {
        PlayerDots dots = new PlayerDots(posse::get, log::add, clock::get);
        assertEquals(DotRule.Audience.POSSE, dots.audience());
        assertEquals(List.of(), dots.keep(viewer, nearby));
    }
}
