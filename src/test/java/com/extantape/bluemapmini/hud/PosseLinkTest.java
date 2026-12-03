package com.extantape.bluemapmini.hud;

import com.extantape.posse.api.ReachService;
import io.papermc.paper.plugin.configuration.PluginMeta;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.ServicesManager;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.function.BiPredicate;

import static org.junit.jupiter.api.Assertions.*;

/** Finding Posse's circles-only check by reflection. Anything short of Posse's own service shows nobody. */
class PosseLinkTest {
    private final Player viewer = Fakes.fake(Player.class, "viewer", Map.of());
    private final Player friend = Fakes.fake(Player.class, "friend", Map.of());
    private final Player stranger = Fakes.fake(Player.class, "stranger", Map.of());

    /** The interface as Posse 0.11.0 to 0.11.2 had it. */
    public interface OlderReachService {
        boolean mayReach(Player from, Player to);
    }

    /** A look-alike whose check can answer something other than true or false, as a broken or odd Posse might. */
    public interface LooseReachService {
        Object inSharedCircle(Player viewer, Player to);
    }

    /** A service whose chat check always says yes, so only the circles check can refuse. */
    private static ReachService circles(BiPredicate<Player, Player> answer) {
        return new ReachService() {
            @Override
            public boolean mayReach(Player from, Player to) {
                return true;
            }

            @Override
            public boolean maySpeak(Player player) {
                return true;
            }

            @Override
            public boolean inSharedCircle(Player viewer, Player to) {
                return answer.test(viewer, to);
            }
        };
    }

    private static Plugin plugin(String version, boolean enabled) {
        PluginMeta meta = Fakes.fake(PluginMeta.class, "meta", Map.of("getVersion", a -> version));
        return Fakes.fake(Plugin.class, "Posse", Map.of("isEnabled", a -> enabled, "getPluginMeta", a -> meta));
    }

    private static PluginManager plugins(Plugin posse) {
        return Fakes.fake(PluginManager.class, "plugins", Map.of("getPlugin", a -> "Posse".equals(a[0]) ? posse : null));
    }

    private static ServicesManager services(Plugin owner, ReachService service) {
        return Fakes.fake(ServicesManager.class, "services", Map.of("getRegistration", a -> {
            assertEquals(ReachService.class, a[0]);
            return service == null ? null
                    : new RegisteredServiceProvider<>(ReachService.class, service, ServicePriority.Normal, owner);
        }));
    }

    @Test
    void theCirclesCheckAnswersAndChatsCheckIsNeverUsed() {
        Plugin posse = plugin("0.11.3", true);
        BiPredicate<Player, Player> reach = PosseLink.find(plugins(posse),
                services(posse, circles((from, to) -> from == viewer && to == friend)));
        assertNotNull(reach);
        assertTrue(reach.test(viewer, friend));
        assertFalse(reach.test(viewer, stranger), "chat would allow this one, as in a shared world");
    }

    @Test
    void aMissingOrDisabledPosseIsNoPosse() {
        ReachService yes = circles((from, to) -> true);
        assertNull(PosseLink.find(plugins(null), services(null, yes)), "missing");
        Plugin disabled = plugin("0.11.3", false);
        assertNull(PosseLink.find(plugins(disabled), services(disabled, yes)), "disabled");
    }

    @Test
    void aPosseWithoutTheCirclesCheckIsMarkedAsLackingIt() {
        for (String version : new String[] {"0.10.0", "something odd"}) {
            Plugin posse = plugin(version, true);
            assertSame(PlayerDots.NO_CIRCLES_CHECK,
                    PosseLink.find(plugins(posse), services(posse, circles((from, to) -> true))), version);
        }
        Plugin older = plugin("0.11.2", true);
        for (String name : new String[] {OlderReachService.class.getName(), "com.extantape.posse.api.NoSuchService"}) {
            assertSame(PlayerDots.NO_CIRCLES_CHECK, PosseLink.find(plugins(older),
                    Fakes.fake(ServicesManager.class, "services", Map.of()), name), name);
        }
        assertFalse(PlayerDots.NO_CIRCLES_CHECK.test(viewer, friend));
    }

    @Test
    void noServiceOrSomeoneElsesServiceIsNoPosse() {
        Plugin posse = plugin("0.11.3", true);
        assertNull(PosseLink.find(plugins(posse), services(posse, null)), "nothing registered");
        Plugin other = Fakes.fake(Plugin.class, "Other", Map.of());
        assertNull(PosseLink.find(plugins(posse), services(other, circles((from, to) -> true))),
                "another plugin's answer");
    }

    @Test
    void aCheckThatThrowsInsidePosseThrowsHereAndIsNeverAYes() {
        Plugin posse = plugin("0.11.3", true);
        BiPredicate<Player, Player> reach = PosseLink.find(plugins(posse), services(posse, circles((from, to) -> {
            throw new UnsupportedOperationException("broken");
        })));
        assertThrows(IllegalStateException.class, () -> reach.test(viewer, friend));
    }

    @Test
    void anAnswerThatIsNotAPlainYesIsANo() {
        Plugin posse = plugin("0.11.3", true);
        for (Object answer : new Object[] {null, "true", 1, Boolean.FALSE}) {
            BiPredicate<Player, Player> reach = loose(posse, answer);
            assertNotNull(reach, String.valueOf(answer));
            assertFalse(reach.test(viewer, friend), "answered " + answer);
        }
        assertTrue(loose(posse, Boolean.TRUE).test(viewer, friend), "control: a plain yes still counts");
    }

    private static BiPredicate<Player, Player> loose(Plugin posse, Object answer) {
        LooseReachService service = (viewer, to) -> answer;
        ServicesManager services = Fakes.fake(ServicesManager.class, "services", Map.of("getRegistration", a ->
                new RegisteredServiceProvider<>(LooseReachService.class, service, ServicePriority.Normal, posse)));
        return PosseLink.find(plugins(posse), services, LooseReachService.class.getName());
    }
}
