# Test audit

Kept by this repo's owning session (Minecraft: Plugins Lead), per `~/Code/CLAUDE.md`, "Test self-audits". Newest first.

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
