package com.extantape.bluemapmini.share;

import com.extantape.bluemapmini.api.CoordinateShareEvent;
import com.extantape.bluemapmini.config.HudConfig.ShareAudience;
import com.extantape.bluemapmini.hud.Fakes;
import com.extantape.posse.api.ReachService;
import io.papermc.paper.plugin.configuration.PluginMeta;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.ServicesManager;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * K997: in Posse's modes a share is filtered by Posse's own checks before the share event, names nobody Posse keeps
 * off the sender's list, and refuses outright when Posse can't be asked. The event can only narrow it.
 */
class PosseShareTest {
    private static final Predicate<Player> EVERYONE_RECEIVES = p -> true;

    // ---- Stand-ins ----

    private static World world(String name) {
        return Fakes.fake(World.class, name, Map.of("getName", a -> name));
    }

    private static final World SURVIVAL = world("survival");
    private static final World KIDS = world("kids");

    /** A player in a world. {@code hidden} and {@code unlisted} are the others this player can't see or has off their list. */
    private static final class Person {
        final String name;
        final World world;
        final Set<Player> hidden = new java.util.HashSet<>();
        final Set<Player> unlisted = new java.util.HashSet<>();
        Player player;

        Person(String name, World world) {
            this.name = name;
            this.world = world;
            Map<String, Function<Object[], Object>> answers = new HashMap<>();
            answers.put("getName", a -> name);
            answers.put("getWorld", a -> world);
            answers.put("canSee", a -> !hidden.contains((Player) a[0]));
            answers.put("isListed", a -> !unlisted.contains((Player) a[0]));
            answers.put("isOnline", a -> true);
            player = Fakes.fake(Player.class, name, answers);
        }
    }

    private final Person tester = new Person("Tester", SURVIVAL);
    private final Person alex = new Person("Alex", SURVIVAL);   // Tester's circle
    private final Person blair = new Person("Blair", SURVIVAL); // another circle, same world
    private final Person casey = new Person("Casey", KIDS);     // Tester's circle, another world

    private List<Player> online() {
        return List.of(tester.player, alex.player, blair.player, casey.player);
    }

    /** Posse as BlueMapMini sees it: chat reaches only Tester's circle. */
    private PosseShareLink.Reach circle() {
        return reach(p -> true, (from, to) -> to == alex.player || to == casey.player || from == to);
    }

    private static PosseShareLink.Reach reach(Predicate<Player> speak, BiPredicate<Player, Player> reach) {
        return reach(speak, reach, true);
    }

    private static PosseShareLink.Reach reach(Predicate<Player> speak, BiPredicate<Player, Player> reach, boolean circlesSetUp) {
        return new PosseShareLink.Reach() {
            @Override
            public boolean circlesSetUp() {
                return circlesSetUp;
            }

            @Override
            public boolean maySpeak(Player sender) {
                return speak.test(sender);
            }

            @Override
            public boolean mayReach(Player from, Player to) {
                return reach.test(from, to);
            }
        };
    }

    private static PosseShareLink.Reach failing() {
        return reach(p -> { throw new IllegalStateException("Posse's maySpeak check failed"); },
                (a, b) -> { throw new IllegalStateException("Posse's mayReach check failed"); });
    }

    // ---- Finding Posse's checks ----

    /** Posse's service as BlueMapMini finds it, with each answer given. */
    private static ReachService service(Predicate<Player> speak, BiPredicate<Player, Player> reach) {
        return new ReachService() {
            @Override
            public boolean circlesSetUp() {
                return true;
            }

            @Override
            public boolean mayReach(Player from, Player to) {
                return reach.test(from, to);
            }

            @Override
            public boolean maySpeak(Player player) {
                return speak.test(player);
            }

            @Override
            public boolean inSharedCircle(Player viewer, Player to) {
                throw new AssertionError("shares never use the circles-only check");
            }
        };
    }

    /** The interface as a Posse without maySpeak would have it. */
    public interface NoSpeakService {
        boolean mayReach(Player from, Player to);
    }

    /** A look-alike whose checks answer something other than true or false, as a broken Posse might. */
    public interface LooseService {
        Object maySpeak(Player player);

        Object circlesSetUp();

        Object mayReach(Player from, Player to);
    }

    private static Plugin posse(String version, boolean enabled) {
        PluginMeta meta = Fakes.fake(PluginMeta.class, "meta", Map.of("getVersion", a -> version));
        return Fakes.fake(Plugin.class, "Posse", Map.of("isEnabled", a -> enabled, "getPluginMeta", a -> meta));
    }

    private static PluginManager plugins(Plugin posse) {
        return Fakes.fake(PluginManager.class, "plugins", Map.of("getPlugin", a -> "Posse".equals(a[0]) ? posse : null));
    }

    private static <T> ServicesManager services(Class<T> type, Plugin owner, T service) {
        return Fakes.fake(ServicesManager.class, "services", Map.of("getRegistration", a -> {
            assertEquals(type, a[0]);
            return service == null ? null : new RegisteredServiceProvider<>(type, service, ServicePriority.Normal, owner);
        }));
    }

    @Test
    void posseChecksAreFoundAndAnswer() {
        Plugin posse = posse("0.11.4", true);
        PosseShareLink.Reach found = PosseShareLink.find(plugins(posse), services(ReachService.class, posse,
                service(p -> p == tester.player, (from, to) -> to == alex.player)));
        assertNotNull(found);
        assertTrue(found.maySpeak(tester.player));
        assertFalse(found.maySpeak(blair.player));
        assertTrue(found.mayReach(tester.player, alex.player));
        assertFalse(found.mayReach(tester.player, blair.player));
    }

    @Test
    void noUsablePosseMeansNoChecks() {
        ReachService yes = service(p -> true, (a, b) -> true);
        assertNull(PosseShareLink.find(plugins(null), services(ReachService.class, null, yes)), "missing");
        Plugin disabled = posse("0.11.4", false);
        assertNull(PosseShareLink.find(plugins(disabled), services(ReachService.class, disabled, yes)), "disabled");
        for (String old : new String[] {"0.10.0", "0.4.0", "something odd"}) {
            Plugin p = posse(old, true);
            assertNull(PosseShareLink.find(plugins(p), services(ReachService.class, p, yes)), "old: " + old);
        }
        Plugin posse = posse("0.11.4", true);
        assertNull(PosseShareLink.find(plugins(posse), services(ReachService.class, posse, null)), "nothing registered");
        Plugin other = Fakes.fake(Plugin.class, "Other", Map.of());
        assertNull(PosseShareLink.find(plugins(posse), services(ReachService.class, other, yes)), "another plugin's service");
        assertNull(PosseShareLink.find(plugins(posse), Fakes.fake(ServicesManager.class, "services", Map.of()),
                NoSpeakService.class.getName()), "a Posse without maySpeak");
        assertNull(PosseShareLink.find(plugins(posse), Fakes.fake(ServicesManager.class, "services", Map.of()),
                "com.extantape.posse.api.NoSuchService"), "no such interface");
    }

    @Test
    void aCheckThatFailsInsidePosseThrowsAndIsNeverAYes() {
        Plugin posse = posse("0.11.4", true);
        PosseShareLink.Reach found = PosseShareLink.find(plugins(posse), services(ReachService.class, posse,
                service(p -> { throw new UnsupportedOperationException("broken"); },
                        (a, b) -> { throw new UnsupportedOperationException("broken"); })));
        assertThrows(IllegalStateException.class, () -> found.maySpeak(tester.player));
        assertThrows(IllegalStateException.class, () -> found.mayReach(tester.player, alex.player));
    }

    @Test
    void anAnswerThatIsNotAPlainYesIsANo() {
        Plugin posse = posse("0.11.4", true);
        for (Object answer : new Object[] {null, "true", 1, Boolean.FALSE}) {
            LooseService loose = new LooseService() {
                public Object maySpeak(Player player) { return answer; }
                public Object circlesSetUp() { return answer; }
                public Object mayReach(Player from, Player to) { return answer; }
            };
            PosseShareLink.Reach found = PosseShareLink.find(plugins(posse),
                    services(LooseService.class, posse, loose), LooseService.class.getName());
            assertNotNull(found, String.valueOf(answer));
            assertFalse(found.maySpeak(tester.player), "answered " + answer);
            assertFalse(found.mayReach(tester.player, alex.player), "answered " + answer);
        }
    }

    // ---- Refusals, before anyone is looked at ----

    @Test
    void posseModesRefuseWhenPosseCannotBeAskedAndSayWhyNamingNobody() {
        for (ShareAudience mode : new ShareAudience[] {ShareAudience.POSSE, ShareAudience.POSSE_WORLD_GROUP}) {
            List<String> logged = new ArrayList<>();
            String why = ShareService.refusal(mode, true, null, false, null, tester.player, logged::add);
            assertEquals(ShareService.OFF_FOR_NOW, why, mode.key);
            assertEquals(List.of(ShareService.POSSE_UNAVAILABLE), logged, "the admin is told why");
            for (String name : new String[] {"Tester", "Alex", "Blair", "Casey"}) {
                assertFalse(why.contains(name) || logged.get(0).contains(name), "names nobody");
            }
        }
    }

    @Test
    void aFailingSpeakCheckRefusesAndANoIsTheSendersOwnRefusal() {
        List<String> logged = new ArrayList<>();
        assertEquals(ShareService.OFF_FOR_NOW, ShareService.refusal(ShareAudience.POSSE, true, null, false, failing(), tester.player, logged::add));
        assertEquals(List.of(ShareService.POSSE_UNAVAILABLE), logged);
        assertEquals(ShareService.NOT_HERE, ShareService.refusal(ShareAudience.POSSE, true, null, false,
                reach(p -> false, (a, b) -> true), tester.player, s -> fail("nothing for the admin")));
        assertNull(ShareService.refusal(ShareAudience.POSSE, true, null, false, circle(), tester.player, s -> fail("nothing to log")));
    }

    @Test
    void anOlderPosseRefusesInEveryModeAndOtherModesNeedNoPosse() {
        for (ShareAudience mode : new ShareAudience[] {ShareAudience.POSSE, ShareAudience.WORLD, ShareAudience.SERVER}) {
            List<String> logged = new ArrayList<>();
            assertEquals(ShareService.OFF_FOR_NOW, ShareService.refusal(mode, true, "older", false, circle(), tester.player, logged::add));
            assertEquals(List.of("older"), logged);
        }
        assertNull(ShareService.refusal(ShareAudience.SERVER, true, null, false, null, tester.player, s -> fail()));
        assertNotNull(ShareService.refusal(ShareAudience.OFF, true, null, false, circle(), tester.player, s -> fail()));
        assertNotNull(ShareService.refusal(ShareAudience.POSSE, false, null, false, circle(), tester.player, s -> fail()), "no send permission");
    }

    // ---- K998: no circles means no shares ----

    private static final ShareAudience[] EVERY_SHARING_MODE = {ShareAudience.POSSE, ShareAudience.POSSE_WORLD_GROUP,
            ShareAudience.WORLD, ShareAudience.WORLD_GROUP, ShareAudience.SERVER};

    private static void namesNobody(String... lines) {
        for (String line : lines) {
            for (String name : new String[] {"Tester", "Alex", "Blair", "Casey"}) assertFalse(line.contains(name), line);
        }
    }

    @Test
    void withPosseInstalledAndNoCirclesEveryModeRefusesNamingNobody() {
        PosseShareLink.Reach noCircles = reach(p -> true, (a, b) -> true, false);
        for (ShareAudience mode : EVERY_SHARING_MODE) {
            List<String> logged = new ArrayList<>();
            String why = ShareService.refusal(mode, true, null, true, noCircles, tester.player, logged::add);
            assertEquals(ShareService.NO_CIRCLES, why, mode.key);
            assertEquals(List.of(ShareService.NO_CIRCLES_LOG), logged, "the admin is told why");
            namesNobody(why, logged.getFirst());
        }
    }

    @Test
    void posseModesRefuseWithNoCirclesEvenIfPosseLooksUninstalled() {
        PosseShareLink.Reach noCircles = reach(p -> true, (a, b) -> true, false);
        for (ShareAudience mode : new ShareAudience[] {ShareAudience.POSSE, ShareAudience.POSSE_WORLD_GROUP}) {
            assertEquals(ShareService.NO_CIRCLES, ShareService.refusal(mode, true, null, false, noCircles, tester.player, s -> {}));
        }
    }

    @Test
    void withPosseInstalledButNotAnsweringOrTooOldEveryModeRefuses() {
        for (ShareAudience mode : EVERY_SHARING_MODE) {
            List<String> logged = new ArrayList<>();
            assertEquals(ShareService.OFF_FOR_NOW, ShareService.refusal(mode, true, null, true, null, tester.player, logged::add), mode.key);
            assertEquals(ShareService.OFF_FOR_NOW, ShareService.refusal(mode, true, null, true, PosseShareLink.TOO_OLD, tester.player, logged::add), mode.key);
            assertEquals(ShareService.OFF_FOR_NOW, ShareService.refusal(mode, true, null, true, failing(), tester.player, logged::add), mode.key);
            assertEquals(List.of(ShareService.POSSE_UNAVAILABLE, ShareService.OLD_POSSE, ShareService.POSSE_UNAVAILABLE), logged);
            namesNobody(logged.toArray(String[]::new));
        }
    }

    @Test
    void aFailingCirclesCheckRefusesAndIsNeverAYes() {
        PosseShareLink.Reach broken = new PosseShareLink.Reach() {
            public boolean maySpeak(Player sender) { return true; }
            public boolean mayReach(Player from, Player to) { return true; }
            public boolean circlesSetUp() { throw new IllegalStateException("Posse's circlesSetUp check failed"); }
        };
        for (ShareAudience mode : EVERY_SHARING_MODE) {
            assertEquals(ShareService.OFF_FOR_NOW, ShareService.refusal(mode, true, null, true, broken, tester.player, s -> {}));
        }
    }

    @Test
    void withCirclesSetUpSharingWorksAsBeforeAndAPausedPosseIsTheSendersOwnRefusal() {
        for (ShareAudience mode : EVERY_SHARING_MODE) {
            assertNull(ShareService.refusal(mode, true, null, true, circle(), tester.player, s -> fail("nothing to log")), mode.key);
            // A paused Posse says no to maySpeak, and no to circlesSetUp.
            assertEquals(ShareService.NOT_HERE, ShareService.refusal(mode, true, null, true,
                    reach(p -> false, (a, b) -> false, false), tester.player, s -> {}), mode.key);
        }
    }

    @Test
    void withoutPosseTheOtherModesNeedNothingFromIt() {
        for (ShareAudience mode : new ShareAudience[] {ShareAudience.WORLD, ShareAudience.WORLD_GROUP, ShareAudience.SERVER}) {
            assertNull(ShareService.refusal(mode, true, null, false, null, tester.player, s -> fail()), mode.key);
        }
    }

    @Test
    void aPosseWithoutTheCirclesQuestionIsMarkedTooOld() {
        Plugin posse = posse("0.11.4", true);
        assertSame(PosseShareLink.TOO_OLD, PosseShareLink.find(plugins(posse),
                Fakes.fake(ServicesManager.class, "services", Map.of()), NoCirclesQuestionService.class.getName()));
        assertFalse(PosseShareLink.TOO_OLD.circlesSetUp());
        assertFalse(PosseShareLink.TOO_OLD.maySpeak(tester.player));
        assertFalse(PosseShareLink.TOO_OLD.mayReach(tester.player, alex.player));
    }

    @Test
    void posseSaysWhetherCirclesAreSetUp() {
        Plugin posse = posse("0.12.0", true);
        for (boolean setUp : new boolean[] {true, false}) {
            ReachService service = new ReachService() {
                public boolean mayReach(Player from, Player to) { return true; }
                public boolean maySpeak(Player player) { return true; }
                public boolean inSharedCircle(Player viewer, Player to) { throw new AssertionError(); }
                public boolean circlesSetUp() { return setUp; }
            };
            assertEquals(setUp, PosseShareLink.find(plugins(posse), services(ReachService.class, posse, service)).circlesSetUp());
        }
    }

    /** The interface as Posse 0.11.x had it: chat checks, but no way to ask whether circles are set up. */
    public interface NoCirclesQuestionService {
        boolean maySpeak(Player player);

        boolean mayReach(Player from, Player to);
    }

    // ---- Who is offered ----

    @Test
    void posseModesOfferOnlyPlayersPosseLetsTheSenderReach() {
        assertEquals(List.of(alex.player, casey.player),
                ShareService.pick(tester.player, online(), ShareAudience.POSSE, false, EVERYONE_RECEIVES, circle()));
        assertEquals(List.of(alex.player),
                ShareService.pick(tester.player, online(), ShareAudience.POSSE_WORLD_GROUP, false, EVERYONE_RECEIVES, circle()),
                "posse-world-group also keeps to the world group");
    }

    @Test
    void withNoPosseToAskNobodyIsOffered() {
        for (ShareAudience mode : new ShareAudience[] {ShareAudience.POSSE, ShareAudience.POSSE_WORLD_GROUP}) {
            assertEquals(List.of(), ShareService.pick(tester.player, online(), mode, false, EVERYONE_RECEIVES, null), mode.key);
        }
    }

    @Test
    void aPlayerPosseTookOffTheListIsNeverOfferedEvenIfReachable() {
        // Posse unlists to hide a name from Tab, and canSee stays true.
        tester.unlisted.add(alex.player);
        PosseShareLink.Reach everyone = reach(p -> true, (a, b) -> true);
        List<Player> offered = ShareService.pick(tester.player, online(), ShareAudience.POSSE, false, EVERYONE_RECEIVES, everyone);
        assertFalse(offered.contains(alex.player));
        assertEquals(List.of(blair.player, casey.player), offered);
    }

    @Test
    void aPlayerHiddenFromTheSenderOrNotTakingSharesIsNotOffered() {
        tester.hidden.add(alex.player);
        assertEquals(List.of(casey.player),
                ShareService.pick(tester.player, online(), ShareAudience.POSSE, false, EVERYONE_RECEIVES, circle()));
        tester.hidden.clear();
        assertEquals(List.of(alex.player),
                ShareService.pick(tester.player, online(), ShareAudience.POSSE, false, p -> p != casey.player, circle()));
    }

    @Test
    void aFailingReachCheckThrowsSoTheShareIsRefusedAndNeverSentToWhoeverIsLeft() {
        assertThrows(IllegalStateException.class,
                () -> ShareService.pick(tester.player, online(), ShareAudience.POSSE, false, EVERYONE_RECEIVES, failing()));
        // One player's check failing must not leave the rest in either.
        PosseShareLink.Reach failsForBlair = reach(p -> true, (a, b) -> {
            if (b == blair.player) throw new IllegalStateException("broken for one player");
            return true;
        });
        assertThrows(IllegalStateException.class,
                () -> ShareService.pick(tester.player, online(), ShareAudience.POSSE, false, EVERYONE_RECEIVES, failsForBlair));
    }

    @Test
    void theEveryoneCountIsOnlyThePlayersPosseAllows() {
        // The dialog's "Send to everyone here (N)" and the chat list use the size of this list.
        assertEquals(2, ShareService.pick(tester.player, online(), ShareAudience.POSSE, false, EVERYONE_RECEIVES, circle()).size());
        tester.unlisted.add(casey.player);
        assertEquals(1, ShareService.pick(tester.player, online(), ShareAudience.POSSE, false, EVERYONE_RECEIVES, circle()).size());
    }

    @Test
    void otherModesNeverAskPosse() {
        PosseShareLink.Reach mustNotBeAsked = reach(p -> fail("asked Posse"), (a, b) -> fail("asked Posse"));
        assertEquals(List.of(alex.player, blair.player, casey.player),
                ShareService.pick(tester.player, online(), ShareAudience.SERVER, false, EVERYONE_RECEIVES, mustNotBeAsked));
        assertEquals(List.of(alex.player, blair.player),
                ShareService.pick(tester.player, online(), ShareAudience.WORLD, false, EVERYONE_RECEIVES, null));
    }

    @Test
    void withPosseInstalledOtherModesOfferOnlyWhoPosseAllows() {
        // K998 review: with Posse installed, Tab and the share dialog never list a name Posse hides, whatever the mode.
        assertEquals(List.of(alex.player, casey.player),
                ShareService.pick(tester.player, online(), ShareAudience.SERVER, true, EVERYONE_RECEIVES, circle()));
        assertEquals(List.of(alex.player),
                ShareService.pick(tester.player, online(), ShareAudience.WORLD, true, EVERYONE_RECEIVES, circle()));
        tester.unlisted.add(alex.player);
        assertEquals(List.of(casey.player),
                ShareService.pick(tester.player, online(), ShareAudience.SERVER, true, EVERYONE_RECEIVES, circle()),
                "a player Posse took off the list isn't offered");
    }

    @Test
    void withPosseInstalledButNotAnsweringNobodyIsOffered() {
        for (ShareAudience mode : ShareAudience.values()) {
            assertEquals(List.of(), ShareService.pick(tester.player, online(), mode, true, EVERYONE_RECEIVES, null), mode.key);
            assertEquals(List.of(), ShareService.pick(tester.player, online(), mode, true, EVERYONE_RECEIVES,
                    PosseShareLink.TOO_OLD), mode.key);
        }
    }

    @Test
    void withPosseInstalledAListenerCanOnlyNarrowInEveryMode() {
        // K998 review: a later listener can't add a recipient Posse didn't approve.
        for (ShareAudience mode : ShareAudience.values()) {
            assertTrue(ShareService.narrowOnly(mode, true), mode.key);
        }
        assertTrue(ShareService.narrowOnly(ShareAudience.POSSE, false));
        assertTrue(ShareService.narrowOnly(ShareAudience.POSSE_WORLD_GROUP, false));
        assertFalse(ShareService.narrowOnly(ShareAudience.SERVER, false), "no Posse: the event works as documented");
        assertFalse(ShareService.narrowOnly(ShareAudience.WORLD, false));
    }

    // ---- Names typed by the sender ----

    @Test
    void anOfflineNameAndAHiddenOneGetTheSameAnswer() {
        // Sam offline: nobody by that name is online at all.
        List<Player> withoutSam = ShareService.pick(tester.player, online(), ShareAudience.POSSE, false, EVERYONE_RECEIVES, circle());
        String offline = ShareService.notSent(ShareService.match("Sam", withoutSam).unmatched());
        // Sam online but in another circle, and so off Tester's list.
        Person sam = new Person("Sam", SURVIVAL);
        tester.unlisted.add(sam.player);
        List<Player> everyone = new ArrayList<>(online());
        everyone.add(sam.player);
        List<Player> withSamOnline = ShareService.pick(tester.player, everyone, ShareAudience.POSSE, false, EVERYONE_RECEIVES, circle());
        ShareService.Named named = ShareService.match("Sam", withSamOnline);
        assertEquals(List.of(), named.found());
        assertEquals(offline, ShareService.notSent(named.unmatched()));
        // Reachable but not taking shares: the same answer again.
        List<Player> alexOff = ShareService.pick(tester.player, online(), ShareAudience.POSSE, false, p -> p != alex.player, circle());
        assertEquals(offline.replace("Sam", "Alex"), ShareService.notSent(ShareService.match("Alex", alexOff).unmatched()));
    }

    @Test
    void namesAreEchoedAsTypedSoTheRealSpellingIsNeverConfirmed() {
        List<Player> offered = ShareService.pick(tester.player, online(), ShareAudience.POSSE, false, EVERYONE_RECEIVES, circle());
        ShareService.Named named = ShareService.match("aLEX, bLAIR bLAIR", offered);
        assertEquals(List.of(alex.player), named.found(), "matching ignores case");
        assertEquals(List.of("bLAIR"), named.unmatched(), "as typed, once");
        assertFalse(ShareService.notSent(named.unmatched()).contains("Blair"));
    }

    @Test
    void everyoneIsReadFromTheNamesSoTabNeedNotOfferItAsAFixedWord() {
        assertTrue(ShareService.meansEveryone("everyone"));
        assertTrue(ShareService.meansEveryone(" Everyone "));
        assertFalse(ShareService.meansEveryone("everyone Alex"));
        assertFalse(ShareService.meansEveryone("Alex"));
        assertFalse(ShareService.meansEveryone(null));
    }

    // ---- The share event can only narrow ----

    private List<Player> fire(boolean narrowOnly, java.util.function.Consumer<CoordinateShareEvent> fire, List<RuntimeException> failures) {
        List<Player> offered = ShareService.pick(tester.player, online(), ShareAudience.POSSE, false, EVERYONE_RECEIVES, circle());
        Set<Player> recipients = new LinkedHashSet<>(offered);
        CoordinateShareEvent event = new CoordinateShareEvent(tester.player, SURVIVAL, 1, 2, 3, recipients);
        return ShareService.afterEvent(tester.player, offered, event, fire, narrowOnly, failures::add);
    }

    /** Fires the event the way Paper does: a listener that throws is logged and the event goes on. */
    private static java.util.function.Consumer<CoordinateShareEvent> paper(java.util.function.Consumer<CoordinateShareEvent> listener) {
        return event -> {
            try {
                listener.accept(event);
            } catch (RuntimeException swallowed) {
                // Paper logs "Could not pass event" and carries on.
            }
        };
    }

    @Test
    void withNoListenerOnlyPlayersPosseAllowsGetIt() {
        // Posse's ShareHook not registered, or Posse couldn't load it.
        List<RuntimeException> failures = new ArrayList<>();
        assertEquals(List.of(alex.player, casey.player), fire(true, e -> {}, failures));
        assertEquals(List.of(), failures);
    }

    @Test
    void aListenerThatThrowsCannotWidenTheShare() {
        List<RuntimeException> failures = new ArrayList<>();
        List<Player> got = fire(true, paper(e -> { throw new IllegalStateException("listener broke"); }), failures);
        assertEquals(List.of(alex.player, casey.player), got, "still only who Posse allowed");
        assertFalse(got.contains(blair.player));
    }

    @Test
    void anEventThatCannotBeFiredSendsNothing() {
        List<RuntimeException> failures = new ArrayList<>();
        assertNull(fire(true, e -> { throw new IllegalStateException("event bus broke"); }, failures));
        assertEquals(1, failures.size(), "the admin is told");
    }

    @Test
    void inPosseModesAPlayerAddedByAListenerIsDropped() {
        List<Player> got = fire(true, e -> e.getRecipients().add(blair.player), new ArrayList<>());
        assertEquals(List.of(alex.player, casey.player), got);
        // Other modes keep the event's documented behavior.
        assertTrue(fire(false, e -> e.getRecipients().add(blair.player), new ArrayList<>()).contains(blair.player));
    }

    @Test
    void aListenerCanStillNarrowOrCancel() {
        assertEquals(List.of(casey.player), fire(true, e -> e.getRecipients().remove(alex.player), new ArrayList<>()));
        assertNull(fire(true, e -> e.setCancelled(true), new ArrayList<>()));
    }
}
