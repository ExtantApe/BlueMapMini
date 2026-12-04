# Test audit

Kept by this repo's owning session (Minecraft: Plugins Lead), per `~/Code/CLAUDE.md`, "Test self-audits". Newest first.

## 2026-12-04: Fullscreen map off by default, and the sharp minimap (0.7.0, D464, K1026)

The fullscreen-off rule is meant to fail closed (anything but `true` is off), so it's covered by unit and bot tests. Unit tests pass. On throwaway Paper 26.3 the live suite passed 403 of 403 with the `sharp` and `fullscreenoff` groups (one skipped, needing a client classpath), and `load`, `loadsharp`, `storage`, `backoff` and `packurl` all passed. A first run of the new groups caught 5 test mistakes (no teleport to the spot checked), fixed before that run. `loadsharp` with 20 players: p95 4.1 KB compressed, largest 4.4 KB, tick 5.9 ms, against 2.1 KB with whole cells. On 26.2 and 26.1.2 the suite passed 403 of 403 (one skipped) and `loadsharp` passed (p95 4.2 KB). `posse` passed 88 of 88 on all three versions with Posse 0.12.0 and the new load-order entry, with no load-order warning; two checks skipped by design (this Posse stops the server when disabled, and no Posse 0.11.x jar was set). `LoadOrderTest` pins the entries.

| Promise | Covered by |
| --- | --- |
| The fullscreen map is off as shipped, with no `fullscreen.enabled` line, and with any value but `true` | `RenderTest.fullscreenIsOffUnlessTheConfigSaysTrue`; live `fullscreenoff`: the shipped config, and the same config with the line removed |
| While it's off, `/map`, `/map zoom` and Sneak + F give one chat line and nothing else: no fullscreen frame, no extra boss bar, no zoom change, the minimap stays | live `fullscreenoff`, each checked for the line, frames, bar count and the minimap still showing; F without sneaking says nothing |
| Help says it's off; `/hud` and its zoom still work | live `fullscreenoff` |
| Switching it off with a reload closes an open fullscreen map | live `fullscreenoff`, with no fullscreen frame afterwards |
| `true` still opens it, and every existing fullscreen check still passes | live `fullscreenoff`, and the existing groups, which now set `fullscreen.enabled: true` |
| `hud.sharp` defaults on, a missing line means on, odd cell sizes and a font that can't fit fall back to whole cells with a warning | `RenderTest.sharpIsOnByDefaultAndNeedsAnEvenCellSize`, `aSharpMinimapThatDoesNotFitFallsBackToWholeCells`; live `sharp`: the console lines for sharp, `false` and cell size 3 |
| Every zoom and size shows the same ground, sharp or not | `RenderTest.everyZoomShowsTheSameWorldSharpOrNot` |
| Every block lands on its own pixel at zoom 2, and 2 by 2 at zoom 1, on both sides of 0 | `RenderTest.aSharpMinimapDrawsEveryBlockAtItsOwnPixel` (simulated client), `mapIsPixelPerfectInEveryConfiguration` (sharp and not, cells 1 to 4, both channels); live `sharp`: zooms 1, 2, 4, 8 and 64 and all three sizes, cell for cell against BlueMap's tiles |
| The sharp map is centred, nets to zero, and the arrow is in the middle | live `sharp` |
| The zoom line says blocks across, and says "sharpest" only where it's true | `RenderTest.theZoomLineSaysWhereTheSharpestViewIs`; live `sharp` for `/hud zoom`, the buttons and zoom 1 |
| Updates stay at most 4 a second and nothing is sent standing still | live `sharp` walk; `loadsharp` with 20 players |
| Update size and build time | `RenderTest.sharpUpdatesStayInBudget` (under 16 KB, under 1 ms); live `sharp` and `loadsharp` |

Gaps skipped: pressing the zoom buttons. The bot can't click chat, and they run `/bluemapmini:hud zoom in` and `out`, which are tested. Sneak + F with a real crouch: bots can't crouch visibly, so the server sees the sneak flag from the input packet, the same way the existing Sneak + F checks do.

## 2026-12-03: Trust-and-safety review fixes for 0.6.0 (K998)

Kids' safety and fail-closed checks, so always covered. Unit tests passed (173, 16 new). `test/live/posse.js` passed 96/96 (one skipped by design) on throwaway Paper 26.1.2, 26.2 and 26.3 with Posse 0.12.0 from its branch and the released 0.11.4.

| Promise | Covered by |
| --- | --- |
| A Posse jar that fails to load counts as installed, so dots and shares stay off | `PossePresenceTest.aPosseJarThatDidNotLoadCountsAsInstalled`, `aJarIsKnownByItsPluginNameWhateverItsFileIsCalled`, `aBrokenJarNamedPosseCounts`, `aJarWithABrokenPluginFileNamedPosseCounts`, `anUnreadablePluginsFolderCountsAsInstalled`, `aLookupThatFailsCountsAsInstalled`; live: a made-up Posse jar whose main class is missing, with `world` and `server`, gives no dots, refuses a share and Tab offers nobody |
| No Posse jar at all still means no Posse | `PossePresenceTest.noPosseJarAtAllIsNoPosse`, `aReadableJarForAnotherPluginDoesNotCount`, `aMissingFolderIsNoPosse`; live controls without Posse (`world` shows the dot, `server` shares) |
| The console line names the cause and no player | `PossePresenceTest.theConsoleLineNamesTheCauseAndNoPlayer`; `DotRuleTest.theStartupLineSaysWhatIsWrongWithPosse`, `theStartupLineNamesNoPlayer`; live: the jar is named, the startup line says Posse didn't load, and no Posse, dots or sharing line names a bot |
| With Posse installed, the dialog and Tab list only players Posse allows, in every mode | `PosseShareTest.withPosseInstalledOtherModesOfferOnlyWhoPosseAllows`, `withPosseInstalledButNotAnsweringNobodyIsOffered` |
| With Posse installed, a share event listener can only narrow, in every mode | `PosseShareTest.withPosseInstalledAListenerCanOnlyNarrowInEveryMode`, with the existing `inPosseModesAPlayerAddedByAListenerIsDropped` for what narrowing does |

Gaps skipped: the Tab and dialog filter in non-Posse modes and the narrowing in every mode are unit tested only. The live no-circles section already refuses shares in those modes before any name is offered, and a live test would need a second rules plugin. A Posse that loads but fails in `onEnable` stops the server from 0.11.4 on, which the existing live check covers.

## 2026-12-02: No circles means no dots or shares, and Posse decides when installed (0.6.0, K998)

Kids' safety and fail-closed checks, so always covered. Unit tests passed (157, 21 new). `test/live/posse.js` passed 88/88 on throwaway Paper 26.1.2, 26.2 and 26.3 (one skipped by design), with Posse 0.12.0 from its branch and the released 0.11.4 as the older Posse. The first run caught a test mistake: the share warning is logged once a minute, so it's now checked once across the three modes.

| Promise | Covered by |
| --- | --- |
| With Posse installed, dots follow Posse whatever `players.audience` says (missing, `world`, bad value) | `DotRuleTest.theEffectiveModeTable`, `aMissingOrBadSettingWithPosseInstalledIsPosse`; `PlayerDotsTest.worldWithPosseInstalledFollowsPosse`, `ifWhetherPosseIsInstalledCantBeToldItCountsAsInstalled`; live: `world` with Posse installed keeps one dot for Tester and none for the others |
| `world` without Posse still shows everyone | `PlayerDotsTest.worldWithoutPosseLeavesTheListAloneAndNeverAsksPosse`; live control without Posse |
| One startup line names the mode and why, and names no player | `DotRuleTest.theStartupLineNamesTheModeAndWhy`, `theStartupLineNamesNoPlayer`; live: the line after reload with `world`, and with no circles, checked for every bot name |
| No circles means no dots | `PlayerDotsTest.withNoCirclesNobodyGetsADotEvenThoughTheCirclesCheckWouldSayYes`; `HudDotsTest.noCirclesSendsNoPositions`; live: Posse reloaded with `circles: []`, three bots sent no dots |
| `posse.bypass` still sees with no circles, and isn't shown to others | `PlayerDotsTest.withNoCirclesAViewerWithBypassStillSeesWhomPosseAllows`; live: Casey with bypass sees three, Tester sees none |
| A paused, missing, failing or older Posse means no dots, bypass included for paused and older | `PlayerDotsTest.aPausedPosseShowsNobodyEvenToBypass`, `aFailingCirclesQuestionMeansNoDots`, `anOldPosseHidesEvenFromBypass`, `aPosseOlderThan012MeansNoDotsAndAsksForAnUpdateOnceWithNoNames`; `PosseLinkTest.aPosseWithoutEitherCheckIsTooOld`; live: paused Posse and the released Posse 0.11.4 |
| Only a plain true from Posse is a yes, and a failed call throws | `PosseLinkTest.anAnswerThatIsNotAPlainYesIsANo`, `aCheckThatThrowsInsidePosseThrowsHereAndIsNeverAYes`; `PosseShareTest.anAnswerThatIsNotAPlainYesIsANo` |
| No circles means no shares, in every mode but `off` when Posse is installed, naming nobody, with a console line | `PosseShareTest.withPosseInstalledAndNoCirclesEveryModeRefusesNamingNobody`, `posseModesRefuseWithNoCirclesEvenIfPosseLooksUninstalled`, `aFailingCirclesCheckRefusesAndIsNeverAYes`; live: refused in `posse`, `world` and `server`, nobody receives it, the log says why |
| An older or silent Posse turns sharing off in every mode | `PosseShareTest.withPosseInstalledButNotAnsweringOrTooOldEveryModeRefuses`, `aPosseWithoutTheCirclesQuestionIsMarkedTooOld`; live: share refused with Posse 0.11.4 |
| Players are told why there are no dots, naming nobody | live: `/hud show players` with no circles |

Gaps skipped: the `posse-world-group` and `world-group` share modes are covered by unit tests only, since they take the same refusal path as the three modes the live test sends in. A Posse jar that failed to load wasn't counted as installed here; the 2026-12-03 entry changes that.

## 2026-12-02: Shares in the Posse modes fail closed (0.5.4, K997)

Kids' safety, so always covered. Unit tests passed (136, 22 new in `PosseShareTest`). `test/live/posse.js` passed 68/68 with one check skipped by design (as on the K908 entry), and the live `share` group passed 31/31, on throwaway Paper 26.1.2, 26.2 and 26.3, with the real Posse 0.11.4 release jar and the 0.11.2 jar for the older-Posse check. The rest of the live suite wasn't rerun, because nothing it covers changed.

| Promise | Covered by |
| --- | --- |
| In the Posse modes a share reaches only players Posse's own checks allow, before the share event fires, so a missing, broken or throwing listener can't widen it | unit `posseModesOfferOnlyPlayersPosseLetsTheSenderReach`, `withNoListenerOnlyPlayersPosseAllowsGetIt`, `aListenerThatThrowsCannotWidenTheShare`; live shares stay in the circle with Posse's listener running |
| The event can only narrow: a player a listener adds is dropped, and an event that can't fire sends nothing | unit `inPosseModesAPlayerAddedByAListenerIsDropped`, `anEventThatCannotBeFiredSendsNothing`, `aListenerCanStillNarrowOrCancel`; live share group, a rules plugin removing a recipient and cancelling |
| No usable Posse means no share, said to the console with no names: missing, disabled, older than 0.11.0 or unreadable, no service, someone else's service, a missing method, a check that throws | unit `noUsablePosseMeansNoChecks`, `aCheckThatFailsInsidePosseThrowsAndIsNeverAYes`, `anAnswerThatIsNotAPlainYesIsANo`, `posseModesRefuseWhenPosseCannotBeAskedAndSayWhyNamingNobody`, `aFailingSpeakCheckRefusesAndANoIsTheSendersOwnRefusal`, `withNoPosseToAskNobodyIsOffered`, `aFailingReachCheckThrowsSoTheShareIsRefusedAndNeverSentToWhoeverIsLeft`; live without Posse (Tab offers nobody though a player is online) and with Posse 0.11.2 |
| A sender Posse won't let speak is refused before any name is looked at | unit `aFailingSpeakCheckRefusesAndANoIsTheSendersOwnRefusal`; live the same refusal for a real name and a made-up one, and Tab offers nothing |
| The dialog, Tab and `/hud share <name>` name nobody Posse keeps off the sender's player list, and the Everyone count counts only who may be reached | unit `aPlayerPosseTookOffTheListIsNeverOfferedEvenIfReachable`, `theEveryoneCountIsOnlyThePlayersPosseAllows`; live the dialog names only the circle-mate with "Send to everyone here (1)", Tab offers only them (with the name half typed too), and a reachable player held off the list gets no dialog entry, no Tab entry, no share by name or by Everyone, with a listed control |
| An offline name and a hidden one get the same answer, so the answer can't show who is online | unit `anOfflineNameAndAHiddenOneGetTheSameAnswer`, `namesAreEchoedAsTypedSoTheRealSpellingIsNeverConfirmed`; live in `posse.js` (a player in another circle and an unlisted one, each against an offline name) and in the share group (a player hidden from the sender) |
| Tab offers `everyone` only when there's someone to send to | unit `everyoneIsReadFromTheNamesSoTabNeedNotOfferItAsAFixedWord`; live Tab offers nothing when refused or with nobody listed |
| The live dot checks can't pass on a missing map | `posse.js`: a bot with no pack or no readable frame now fails the shutdown check, which covers all four bots |

- Paper sends no Tab answer when there's nothing to suggest, so each "Tab offers nothing" check first gets a real answer from the same bot as a control.
- The unlisted case uses a test helper that takes a player off the sender's list every tick, because Posse lists anyone chat reaches.
- Not covered: pressing the dialog's buttons (the bot can't click them; they call the same code as `/hud share <names>` and `everyone`), and a real game client.
- Out of scope here: Posse with no circles set up still allows every dot and every share. That's K998.

## 2026-12-02: Player dots, the fail-closed paths left over from 0.5.3 (K908)

No plugin code changed; the jar is still 0.5.3. Unit tests passed (114, one new). `test/live/posse.js` passed 53/53 on throwaway Paper 26.1.2, 26.2 and 26.3 with the real Posse 0.11.4 release jar, with one check skipped by design (below), and 53/53 on 26.3 with the real Posse 0.11.3 release jar. Each run also used the real Posse 0.11.2 release jar for the older-Posse check. The rest of the live suite wasn't rerun, because nothing it covers changed.

| Promise | Covered by |
| --- | --- |
| An answer from Posse that isn't a plain yes (null, a string, a number, false) hides the dot | unit `PosseLinkTest.anAnswerThatIsNotAPlainYesIsANo`, with a plain yes as the control |
| A real Posse without the circles-only check shows nobody, even to a circle-mate, and the console asks for an update once, naming nobody | live with Posse 0.11.2: two players in one circle get no dots either way, one console line with no names, `/hud show players` says why, and `world` brings the dot back (control). Closes the gap skipped on 2026-11-30 |
| With Posse 0.11.4 and newer, disabling Posse while the server runs shuts it down, and no dot outside a circle goes out on the way | live with 0.11.4: the server exits by itself, every player is disconnected with Posse's message, and no map frame sent after the disable shows a dot for anyone outside the viewer's circle |
| With Posse 0.11.3, disabling Posse while the server runs leaves no dots, a console warning and a line for the player | live with 0.11.3 (the same checks as 2026-11-30, now run only when Posse doesn't stop the server); unit `PlayerDotsTest.posseIsAskedAfreshEveryTimeSoDisablingItDropsTheDots` |

- Skipped by design: with 0.11.4 the "Posse disabled mid-run: no dots" check can't run, because nobody is left on the server to be sent a map. The 0.11.3 run and the unit tests cover BlueMapMini's side of it.
- Gap skipped: Posse with no circles set up allows every dot. That's Posse's rule for its circles check (live check "With no circles, Tester is sent all three dots"), and BlueMapMini can't tell an empty circle list from a deliberate one through Posse's API.
- Still not covered live: a repeated or misplaced key and a broken `config.yml` (as on 2026-11-30). No real game client has been used.

## 2026-11-30: Player dots follow Posse (0.5.3)

Fails closed, so it's always covered. The unit tests passed (113). The live checks in `test/live/posse.js` passed 46/46 with the real Posse 0.11.3 on 26.1.2, 26.2 and 26.3, and the rest of the live suite passed 341/341 on each, with the client font check skipped.

| Promise | Covered by |
| --- | --- |
| With `posse`, a refused player gets no dot and an allowed one does | unit `PlayerDotsTest.aRefusedPlayerGetsNoDotAndAnAllowedOneDoes`, `HudDotsTest.onlyAPlayerTheCirclesCheckAllowsHasAPositionSent`; live one dot for each of two players in one circle, none for a player in another, none for a player in no circle, minimap and fullscreen map; `posse.bypass` seen and seeing; every dot when Posse has no circles |
| Dots follow circles only, never chat's reach check, so a shared world adds nobody | unit `PosseLinkTest.theCirclesCheckAnswersAndChatsCheckIsNeverUsed`; live in a world that isn't circle-only, chat reaches a player in another circle (control) and neither gets the other's dot. Posse's own unit tests cover what the circles check answers |
| A Posse without the circles check means no dots, said once with no names | unit `PosseLinkTest.aPosseWithoutTheCirclesCheckIsMarkedAsLackingIt`, `PlayerDotsTest.aPosseWithoutTheCirclesCheckMeansNoDotsAndIsSaidOnceWithNoNames` |
| No dots with Posse missing, disabled, unregistered, someone else's service, or throwing | unit `PosseLinkTest`, `PlayerDotsTest.aMissingPosseMeansNoDots`, `oneFailingCallDropsEveryDotIncludingOnesAlreadyAllowed`, `aFailingLookupMeansNoDots`, `HudDotsTest.noPosseAnOldPosseOrAFailingCheckSendsNoPositions`; live without Posse, and Posse disabled while the server runs |
| No dots while Posse is paused | unit `aPosseThatSaysNoToEveryoneAsItDoesWhilePausedLeavesNoDots`; live Posse started paused by a broken Posse config, with two bots given `posse.bypass` as they log in |
| Being allowed by Posse doesn't undo the other filters | unit `HudDotsTest.sharingACircleDoesNotBringBackAPlayerAnotherFilterHides` (vanished, spectator, hidden in BlueMap, out of range); the existing live suite covers invisibility |
| Posse is asked every time, so a change takes effect on the next frame | unit `posseIsAskedAfreshEveryTimeSoDisablingItDropsTheDots` |
| A bad value, and a broken, empty or unreadable config, count as `posse` | unit `DotRuleTest`; live a bad value |
| A misspelled or misplaced `audience` key, or a repeated key, counts as `posse`; other unknown keys under `players:` only warn; real settings and ordinary words elsewhere are left alone | unit `DotRuleTest.aTopLevelAudienceIsPosse`, `aTopLevelAudienceIsPosseEvenBesideAGoodSetting`, `aMisspelledKeyThatLooksLikeAudienceIsPosse`, `aLookalikeIsPosseWhateverItSaysAndBesideAGoodSetting`, `anAudienceInTheWrongSectionIsPosse`, `aRepeatedKeyIsPosse`, `anUnknownKeyUnderPlayersWarnsAndKeepsTheSetting`, `everyRealPlayersSettingIsKnown`, `ordinaryWordsElsewhereAreNotTakenForAudience`, `theShippedConfigSaysWorld`; live a misspelled `players.audience`, alone and beside `audience: world`, counts as `posse` and the console says so. No live check of a repeated or misplaced key |
| `world` and a config without the key behave as before | unit `DotRuleTest.aReadableFileWithoutTheSettingKeepsTheOldBehavior`, `PlayerDotsTest.worldLeavesTheListAloneAndNeverAsksPosse`; live `world` shows everyone |

- The unit tests call the filtering method with stand-in players. The live checks show what a bot's client is sent. No real game client has been used.
- Gap skipped: no live run with a Posse older than 0.11.3. It would need a second Posse jar, and the unit tests cover finding no circles check.
- Gap skipped: a broken `config.yml` isn't tried on a server. Bukkit would fall back to the jar's defaults for every setting, which opens the pack server on every address. `DotRuleTest` covers how the file is read.
## 2026-11-25: Posse rename (0.5.0)

| Promise | Covered by |
| --- | --- |
| `posse` and `posse-world-group` read; the old `mayor` values are unknown, so sharing is off | unit `PosseGuardTest.theOldMayorNameIsNotAnAudience`; live "The old audience ... is unknown" (26.1.2 and 26.2) |
| Posse modes fail closed with no Posse or one older than 0.11.0 | unit `PosseGuardTest`; live "audience: posse with no Posse installed stays off" |
| No old key is read: only the old keys means off | unit `ShareConfigTest.olderShareKeysAloneMeanOff` |
| Shares follow Posse's circles | live `posse.js` (8 checks, real Posse 0.11.0), on 26.1.2, 26.2 and 26.3 |

Gaps skipped: 26.1.2 and 26.2 weren't rerun after the old share keys were dropped; unit tests cover that parse, and 26.3 reran with the final code.

## 2026-11-24: share.audience (0.4.1)

| Promise | Covered by |
| --- | --- |
| One `share.audience` setting; unknown values fail closed with a warning, at startup and after a reload | unit `ShareConfigTest.explicitAudienceIsRead`, `bareOffIsOffWithoutAWarning`; live "An unknown audience fails closed, with a warning" |
| A bare `off` means off, with no warning | unit `bareOffIsOffWithoutAWarning`; live "audience: off gives no typo warning" |
| An upgrade never widens sharing | unit `olderFileWithRequireMayorBecomesMayorWithinTheWorldGroup`, `serverWithOldDefaultsAndAllOnlineBecomesMayor` |
| `mayor` follows Mayor's circles and stays off without Mayor | live `mayor` (8 checks, real Mayor 0.7.0); live "audience: mayor with no Mayor installed stays off (fail closed)" |
| `world-group` and `server` reach who they say | live "world-group leaves out a player in another world", "server reaches a player in another world" |

- Gap found and fixed: `test/live/run.sh` took the first jar in `build/libs`, so runs after a version bump could test an old build. It now refuses when there's more than one.
- Gaps skipped: `world` and `mayor-world-group` have no live check of their own; unit tests cover how they're read, and the share code is the same path as `world-group` and `mayor`.

## 2026-11-10: pack.bind (0.2.1)

| Promise | Covered by |
| --- | --- |
| Empty `pack.bind` listens on every address, as before | unit `ListenAddressTest.emptyListensOnEveryAddressAsBefore` |
| `127.0.0.1` keeps the pack server on this machine: it answers on loopback, refuses the machine's network address, and downloads from loopback still work | unit `loopbackStaysOnThisMachine`, `aServerReallyListensOnlyWhereTold`; live "pack.bind 127.0.0.1: the pack port answers on loopback", "…refused on this machine's network address", and every pack download in the suite (all groups now run with it) |
| A host name or typo never widens to every address | unit `aHostNameOrTypoIsRefusedNotWidened` |

Live suite 335/335 on Paper 26.1.2.


## 2026-11-09: first full audit (at 0.2.0)

The README's Testing section already lists what the live suite covers, check by check, so this audit starts from the promises that matter most for children's safety and privacy and for failing closed, then confirms the rest map to the Testing list.

| Promise | Covered by |
| --- | --- |
| **Shares reach only players in the sender's world group who can see the sender, have `bluemapmini.share.receive`, and haven't turned shares off** | live `suite.js` share group: one person, world group with the Nether, another world excluded, shares off, receive and send permissions, players hidden from the sender |
| **A rules plugin (Mayor) can remove recipients or cancel a share** | live share group (stand-in rules plugin); live `mayor.js` with the real Mayor 0.2.0: shares stay inside circles, a no-circle sender in a circle-only world sends nothing |
| **Fail closed with an older Mayor: sharing off, admin told** | live `mayor.js` with the real Mayor 0.1.1; unit `MayorGuardTest` (including an unreadable version) |
| Sharing limits: cooldown, console log, `share.enabled: false` | live share group |
| Other players hidden by vanish, `hidePlayer`, spectator, invisibility, BlueMap, radius, other dimensions, `bluemapmini.seeplayers` | live players group |
| Players keep their HUD settings across the rename | unit `PlayerSettingsTest` (settings saved under the original keys still load) |
| Everything else in the README (map accuracy, icons, clock, themes, one boss bar, updates, pack handling, life cycle, bad data, other setups) | the README's Testing list, check by check, in `test/live/suite.js`, `packurl.js`, `storage.js` and `backoff.js` |

**Gaps added this audit:** none new. The old-name deny checks, the Mayor joint test and the guard tests were added with 0.2.0 earlier the same day, and all passed on Paper 26.1.2, 26.2 and 26.3.

**Skipped, with reasons:**
- Pressing the buttons in the `/hud share` dialog: the bot's protocol library can't click a dialog button. The buttons call the same code `/hud share <names>` and `/hud share everyone` test.
- How it looks in a real game client: the README's status line says so; it's on the real-client list.
