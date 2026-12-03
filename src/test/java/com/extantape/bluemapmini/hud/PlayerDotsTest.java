package com.extantape.bluemapmini.hud;

import com.extantape.bluemapmini.config.DotRule;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * players.audience: posse. A dot only when Posse allows it, no dots at all on any doubt, and no dots when Posse has no
 * circles, except for a viewer with posse.bypass (K998).
 */
class PlayerDotsTest {
    private final Player viewer = player("viewer");
    private final Player friend = player("friend");
    private final Player stranger = player("stranger");
    private final List<Player> nearby = List.of(friend, stranger);

    private final AtomicReference<PosseCircles> posse = new AtomicReference<>();
    private final AtomicBoolean installed = new AtomicBoolean(true);
    private final AtomicLong clock = new AtomicLong();
    private final List<String> log = new ArrayList<>();
    private Predicate<Player> bypass = p -> false;

    private static Player player(String name) {
        return Fakes.fake(Player.class, name, Map.of());
    }

    /** Posse with circles set up or not, and its circles-only answer. */
    static PosseCircles circles(boolean setUp, BiPredicate<Player, Player> inSharedCircle) {
        return new PosseCircles() {
            @Override
            public boolean circlesSetUp() {
                return setUp;
            }

            @Override
            public boolean inSharedCircle(Player viewer, Player other) {
                return inSharedCircle.test(viewer, other);
            }
        };
    }

    private PlayerDots dots(DotRule.Audience audience) {
        PlayerDots dots = new PlayerDots(posse::get, installed::get, p -> bypass.test(p), log::add, clock::get);
        dots.audience(audience);
        return dots;
    }

    @Test
    void aRefusedPlayerGetsNoDotAndAnAllowedOneDoes() {
        posse.set(circles(true, (from, to) -> from == viewer && to == friend));
        assertEquals(List.of(friend), dots(DotRule.Audience.POSSE).keep(viewer, nearby));
        assertTrue(log.isEmpty());
    }

    // ---- K998: no circles means no dots ----

    @Test
    void withNoCirclesNobodyGetsADotEvenThoughTheCirclesCheckWouldSayYes() {
        posse.set(circles(false, (from, to) -> true));
        PlayerDots dots = dots(DotRule.Audience.POSSE);
        assertEquals(List.of(), dots.keep(viewer, nearby));
        assertFalse(dots.offForWantOfPosse(), "Posse answered");
        assertTrue(dots.offForNoCircles(viewer), "so the player is told why");
        assertEquals(Boolean.FALSE, dots.circlesSetUp());
        assertTrue(log.isEmpty(), "nothing is wrong with Posse, so there's no warning");
    }

    @Test
    void withNoCirclesAViewerWithBypassStillSeesWhomPosseAllows() {
        bypass = p -> p == viewer;
        posse.set(circles(false, (from, to) -> true));
        PlayerDots dots = dots(DotRule.Audience.POSSE);
        assertEquals(nearby, dots.keep(viewer, nearby));
        assertFalse(dots.offForNoCircles(viewer));
        assertEquals(List.of(), dots.keep(friend, List.of(viewer, stranger)), "a bypass holder isn't shown to others");
    }

    @Test
    void aPausedPosseShowsNobodyEvenToBypass() {
        bypass = p -> true;
        posse.set(circles(false, (from, to) -> false));
        assertEquals(List.of(), dots(DotRule.Audience.POSSE).keep(viewer, nearby));
    }

    @Test
    void aFailingCirclesQuestionMeansNoDots() {
        posse.set(new PosseCircles() {
            @Override
            public boolean circlesSetUp() {
                throw new IllegalStateException("broken");
            }

            @Override
            public boolean inSharedCircle(Player viewer, Player other) {
                return true;
            }
        });
        PlayerDots dots = dots(DotRule.Audience.POSSE);
        assertEquals(List.of(), dots.keep(viewer, nearby));
        assertTrue(dots.offForWantOfPosse());
        assertNull(dots.circlesSetUp());
    }

    @Test
    void anUnreadableBypassMeansNoDotsWithNoCircles() {
        bypass = p -> {
            throw new IllegalStateException("permissions");
        };
        posse.set(circles(false, (from, to) -> true));
        assertEquals(List.of(), dots(DotRule.Audience.POSSE).keep(viewer, nearby));
    }

    @Test
    void aPosseOlderThan012MeansNoDotsAndAsksForAnUpdateOnceWithNoNames() {
        posse.set(PosseCircles.TOO_OLD);
        PlayerDots dots = dots(DotRule.Audience.POSSE);
        for (long at : new long[] {0, 60_000, 600_000}) {
            clock.set(at);
            assertEquals(List.of(), dots.keep(viewer, nearby));
            dots.warnIfOff();
        }
        assertTrue(dots.offForWantOfPosse(), "so the player is told why");
        assertEquals(List.of(PlayerDots.LACKS_WARNING), log);
        assertTrue(log.getFirst().contains("0.12.0"));
        for (String name : new String[] {"viewer", "friend", "stranger"}) assertFalse(log.getFirst().contains(name));
    }

    @Test
    void anOldPosseHidesEvenFromBypass() {
        bypass = p -> true;
        posse.set(PosseCircles.TOO_OLD);
        assertEquals(List.of(), dots(DotRule.Audience.POSSE).keep(viewer, nearby));
    }

    // ---- K998: with Posse installed, dots follow Posse whatever the file says ----

    @Test
    void worldWithPosseInstalledFollowsPosse() {
        installed.set(true);
        posse.set(circles(true, (from, to) -> to == friend));
        PlayerDots dots = dots(DotRule.Audience.WORLD);
        assertEquals(DotRule.Audience.POSSE, dots.effective());
        assertEquals(List.of(friend), dots.keep(viewer, nearby));
        posse.set(circles(false, (from, to) -> true));
        assertEquals(List.of(), dots.keep(viewer, nearby), "and no circles means no dots");
        posse.set(null);
        assertEquals(List.of(), dots.keep(viewer, nearby), "and a disabled or failing Posse means no dots");
    }

    @Test
    void worldWithoutPosseLeavesTheListAloneAndNeverAsksPosse() {
        installed.set(false);
        PlayerDots dots = new PlayerDots(() -> fail("Posse was asked"), installed::get, p -> fail("bypass was asked"),
                log::add, clock::get);
        dots.audience(DotRule.Audience.WORLD);
        assertEquals(nearby, dots.keep(viewer, nearby));
        assertFalse(dots.offForWantOfPosse());
        assertFalse(dots.offForNoCircles(viewer));
        assertTrue(log.isEmpty());
    }

    @Test
    void ifWhetherPosseIsInstalledCantBeToldItCountsAsInstalled() {
        PlayerDots dots = new PlayerDots(posse::get, () -> {
            throw new IllegalStateException("plugin manager");
        }, p -> false, log::add, clock::get);
        dots.audience(DotRule.Audience.WORLD);
        assertTrue(dots.posseInstalled());
        assertEquals(List.of(), dots.keep(viewer, nearby));
    }

    // ---- Doubt means no dots ----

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
            posse.set(circles(true, (from, to) -> {
                if (to == stranger) failure.run();
                return true;
            }));
            PlayerDots dots = dots(DotRule.Audience.POSSE);
            assertEquals(List.of(), dots.keep(viewer, nearby));
            assertTrue(dots.offForWantOfPosse());
        }
    }

    @Test
    void aFailingLookupMeansNoDots() {
        PlayerDots dots = new PlayerDots(() -> {
            throw new IllegalStateException("services manager");
        }, installed::get, p -> false, log::add, clock::get);
        dots.audience(DotRule.Audience.POSSE);
        assertEquals(List.of(), dots.keep(viewer, nearby));
        assertTrue(dots.offForWantOfPosse());
    }

    @Test
    void posseIsAskedAfreshEveryTimeSoDisablingItDropsTheDots() {
        PlayerDots dots = dots(DotRule.Audience.POSSE);
        posse.set(circles(true, (from, to) -> true));
        assertEquals(nearby, dots.keep(viewer, nearby));
        posse.set(null);
        assertEquals(List.of(), dots.keep(viewer, nearby));
        posse.set(circles(true, (from, to) -> true));
        assertEquals(nearby, dots.keep(viewer, nearby));
        assertFalse(dots.offForWantOfPosse());
    }

    @Test
    void aFailureIsRememberedUntilACallWorks() {
        PlayerDots dots = dots(DotRule.Audience.POSSE);
        posse.set(circles(true, (from, to) -> {
            throw new IllegalStateException("broken");
        }));
        dots.keep(viewer, nearby);
        posse.set(circles(true, (from, to) -> true));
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
    void beforeTheConfigIsReadTheRuleIsPosse() {
        installed.set(false);
        PlayerDots dots = new PlayerDots(posse::get, installed::get, p -> false, log::add, clock::get);
        assertEquals(DotRule.Audience.POSSE, dots.audience());
        assertEquals(List.of(), dots.keep(viewer, nearby));
    }
}
