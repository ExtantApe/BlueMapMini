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

/** Finding Posse's circle checks by reflection. Anything short of Posse's own up-to-date service shows nobody. */
class PosseLinkTest {
    private final Player viewer = Fakes.fake(Player.class, "viewer", Map.of());
    private final Player friend = Fakes.fake(Player.class, "friend", Map.of());
    private final Player stranger = Fakes.fake(Player.class, "stranger", Map.of());

    /** The interface as Posse 0.11.0 to 0.11.2 had it. */
    public interface OlderReachService {
        boolean mayReach(Player from, Player to);
    }

    /** The interface as Posse 0.11.3 and 0.11.4 had it: the circles check, but no way to ask whether there are any. */
    public interface NoCirclesQuestionReachService {
        boolean mayReach(Player from, Player to);

        boolean inSharedCircle(Player viewer, Player to);
    }

    /** A look-alike whose checks can answer something other than true or false, as a broken or odd Posse might. */
    public interface LooseReachService {
        Object circlesSetUp();

        Object inSharedCircle(Player viewer, Player to);
    }

    /** A service with circles set up whose chat check always says yes, so only the circles check can refuse. */
    private static ReachService circles(BiPredicate<Player, Player> answer) {
        return circles(true, answer);
    }

    private static ReachService circles(boolean setUp, BiPredicate<Player, Player> answer) {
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

            @Override
            public boolean circlesSetUp() {
                return setUp;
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
        Plugin posse = plugin("0.12.0", true);
        PosseCircles found = PosseLink.find(plugins(posse),
                services(posse, circles((from, to) -> from == viewer && to == friend)));
        assertNotNull(found);
        assertNotSame(PosseCircles.TOO_OLD, found);
        assertTrue(found.inSharedCircle(viewer, friend));
        assertFalse(found.inSharedCircle(viewer, stranger), "chat would allow this one, as in a shared world");
    }

    @Test
    void posseSaysWhetherCirclesAreSetUp() {
        Plugin posse = plugin("0.12.0", true);
        assertTrue(PosseLink.find(plugins(posse), services(posse, circles(true, (a, b) -> true))).circlesSetUp());
        assertFalse(PosseLink.find(plugins(posse), services(posse, circles(false, (a, b) -> true))).circlesSetUp());
    }

    @Test
    void aMissingOrDisabledPosseIsNoPosse() {
        ReachService yes = circles((from, to) -> true);
        assertNull(PosseLink.find(plugins(null), services(null, yes)), "missing");
        Plugin disabled = plugin("0.12.0", false);
        assertNull(PosseLink.find(plugins(disabled), services(disabled, yes)), "disabled");
    }

    @Test
    void aPosseWithoutEitherCheckIsTooOld() {
        for (String version : new String[] {"0.10.0", "something odd"}) {
            Plugin posse = plugin(version, true);
            assertSame(PosseCircles.TOO_OLD,
                    PosseLink.find(plugins(posse), services(posse, circles((from, to) -> true))), version);
        }
        Plugin older = plugin("0.11.4", true);
        for (String name : new String[] {OlderReachService.class.getName(), NoCirclesQuestionReachService.class.getName(),
                "com.extantape.posse.api.NoSuchService"}) {
            assertSame(PosseCircles.TOO_OLD, PosseLink.find(plugins(older),
                    Fakes.fake(ServicesManager.class, "services", Map.of()), name), name);
        }
        assertFalse(PosseCircles.TOO_OLD.circlesSetUp());
        assertFalse(PosseCircles.TOO_OLD.inSharedCircle(viewer, friend));
    }

    @Test
    void noServiceOrSomeoneElsesServiceIsNoPosse() {
        Plugin posse = plugin("0.12.0", true);
        assertNull(PosseLink.find(plugins(posse), services(posse, null)), "nothing registered");
        Plugin other = Fakes.fake(Plugin.class, "Other", Map.of());
        assertNull(PosseLink.find(plugins(posse), services(other, circles((from, to) -> true))),
                "another plugin's answer");
    }

    @Test
    void aCheckThatThrowsInsidePosseThrowsHereAndIsNeverAYes() {
        Plugin posse = plugin("0.12.0", true);
        PosseCircles found = PosseLink.find(plugins(posse), services(posse, circles((from, to) -> {
            throw new UnsupportedOperationException("broken");
        })));
        assertThrows(IllegalStateException.class, () -> found.inSharedCircle(viewer, friend));
        ReachService brokenSetUp = new ReachService() {
            public boolean mayReach(Player from, Player to) { return true; }
            public boolean maySpeak(Player player) { return true; }
            public boolean inSharedCircle(Player viewer, Player to) { return true; }
            public boolean circlesSetUp() { throw new UnsupportedOperationException("broken"); }
        };
        assertThrows(IllegalStateException.class,
                () -> PosseLink.find(plugins(posse), services(posse, brokenSetUp)).circlesSetUp());
    }

    @Test
    void anAnswerThatIsNotAPlainYesIsANo() {
        Plugin posse = plugin("0.12.0", true);
        for (Object answer : new Object[] {null, "true", 1, Boolean.FALSE}) {
            PosseCircles found = loose(posse, answer);
            assertNotNull(found, String.valueOf(answer));
            assertFalse(found.inSharedCircle(viewer, friend), "answered " + answer);
            assertFalse(found.circlesSetUp(), "answered " + answer);
        }
        assertTrue(loose(posse, Boolean.TRUE).inSharedCircle(viewer, friend), "control: a plain yes still counts");
        assertTrue(loose(posse, Boolean.TRUE).circlesSetUp(), "control: a plain yes still counts");
    }

    private static PosseCircles loose(Plugin posse, Object answer) {
        LooseReachService service = new LooseReachService() {
            public Object circlesSetUp() { return answer; }
            public Object inSharedCircle(Player viewer, Player to) { return answer; }
        };
        ServicesManager services = Fakes.fake(ServicesManager.class, "services", Map.of("getRegistration", a ->
                new RegisteredServiceProvider<>(LooseReachService.class, service, ServicePriority.Normal, posse)));
        return PosseLink.find(plugins(posse), services, LooseReachService.class.getName());
    }
}
