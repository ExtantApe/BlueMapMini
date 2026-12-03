package com.extantape.bluemapmini.hud;

import com.extantape.bluemapmini.config.DotRule;
import com.extantape.bluemapmini.config.HudConfig;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

/** The positions the HUD's player list sends as dots: the other filters first, then players.audience. */
class HudDotsTest {
    private final World world = Fakes.fake(World.class, "world", Map.of());
    private final Player viewer = at("viewer", 0, 0, GameMode.SURVIVAL, false);
    private final Player friend = at("friend", 10, 20, GameMode.SURVIVAL, false);
    private final Player stranger = at("stranger", -30, 40, GameMode.SURVIVAL, false);
    /** Hide the vanished and spectators. Invisibility stays off, because its effect type needs a running server. */
    private final HudConfig.Players rules = new HudConfig.Players(100, true, true, false, true, false);

    /** The metadata flag vanish plugins set is deprecated in Paper, and the HUD still reads it. */
    @SuppressWarnings("deprecation")
    private Player at(String name, int x, int z, GameMode mode, boolean vanished) {
        return Fakes.fake(Player.class, name, Map.of(
                "getLocation", a -> new Location(world, x, 64, z),
                "getGameMode", a -> mode,
                "getMetadata", a -> vanished
                        ? List.of(new FixedMetadataValue(Fakes.fake(Plugin.class, "vanisher", Map.of()), true))
                        : List.of(),
                "canSee", a -> true));
    }

    private int[] sent(BiPredicate<Player, Player> posse, Predicate<Player> hiddenOnWebMap, Player... others) {
        return sent(posse == null ? null : PlayerDotsTest.circles(true, posse), hiddenOnWebMap, others);
    }

    private int[] sent(PosseCircles posse, Predicate<Player> hiddenOnWebMap, Player... others) {
        PlayerDots dots = new PlayerDots(() -> posse, () -> true, p -> false, line -> {}, () -> 0);
        dots.audience(DotRule.Audience.POSSE);
        List<Player> nearby = new ArrayList<>(List.of(others));
        nearby.add(viewer);
        return HudManager.dotPositions(dots, viewer, new Location(world, 0, 64, 0), nearby, rules, hiddenOnWebMap);
    }

    @Test
    void onlyAPlayerTheCirclesCheckAllowsHasAPositionSent() {
        assertArrayEquals(new int[] {10, 20}, sent((a, b) -> b == friend, p -> false, friend, stranger));
    }

    @Test
    void noPosseAnOldPosseOrAFailingCheckSendsNoPositions() {
        assertArrayEquals(new int[0], sent((PosseCircles) null, p -> false, friend, stranger));
        assertArrayEquals(new int[0], sent(PosseCircles.TOO_OLD, p -> false, friend, stranger));
        assertArrayEquals(new int[0], sent((a, b) -> {
            throw new IllegalStateException("broken");
        }, p -> false, friend, stranger));
    }

    @Test
    void noCirclesSendsNoPositions() {
        assertArrayEquals(new int[0], sent(PlayerDotsTest.circles(false, (a, b) -> true), p -> false, friend, stranger));
    }

    @Test
    void sharingACircleDoesNotBringBackAPlayerAnotherFilterHides() {
        Player vanished = at("vanished", 1, 1, GameMode.SURVIVAL, true);
        Player spectator = at("spectator", 2, 2, GameMode.SPECTATOR, false);
        Player farAway = at("far", 500, 0, GameMode.SURVIVAL, false);
        assertArrayEquals(new int[] {10, 20},
                sent((a, b) -> true, p -> p == stranger, friend, stranger, vanished, spectator, farAway));
    }
}
