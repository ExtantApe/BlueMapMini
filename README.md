# BlueMapMini

BlueMapMini: a BlueMap minimap and coordinates HUD for Paper, rendered in game from [BlueMap](https://bluemap.bluecolored.de/)'s own tiles, at up to one block per GUI pixel. A fullscreen map is there too, switched off by default. It's an add-on to BlueMap, not a separate map: it needs BlueMap on the server and shows what BlueMap has rendered. It uses a small resource pack with its own namespace: no client mods, no shader overrides and no held map items.

It's an unofficial add-on for BlueMap and isn't affiliated with BlueMap's authors.

**Status:** pre-release, version 0.7.0. 0.7.0 draws the minimap at one block per GUI pixel at zoom 2, switches the fullscreen map off by default, and moves where the HUD starts; read [its release notes](docs/releases/v0.7.0.md) before upgrading. The 0.7.0 changes pass the unit tests, and the full bot suite, the 20-player load test and the Posse checks passed on throwaway Paper 26.1.2, 26.2 and 26.3 servers. It hasn't been seen in a real game client. Shares and player dots need Posse 0.12.0 or newer when Posse is installed. 0.6.0 makes dots follow Posse whenever it's installed, and turns dots and shares off until Posse has circles set up; read [its release notes](docs/releases/v0.6.0.md) before upgrading. A Posse jar that fails to load counts as installed, so dots and shares fail closed. It passed the unit tests (173) and the live `posse` test (96 checks, one skipped by design) on throwaway Paper 26.1.2, 26.2 and 26.3, with Posse 0.12.0 and the released 0.11.4. The rest of the live suite wasn't rerun, and it hasn't been seen in a real game client. 0.5.4 makes shares in the Posse modes check Posse themselves, so they fail closed. It passed the unit tests (136), the live `posse` test (68 checks, one skipped by design, with the real Posse 0.11.4) and the live `share` group (31 checks) on throwaway Paper 26.1.2, 26.2 and 26.3; the rest of the live suite wasn't rerun. 0.5.3 adds `players.audience`, so player dots can follow Posse's circles. It passed the unit tests (113), the live `posse` test (46 checks, with the real Posse 0.11.3) and the rest of the live suite (341 checks, one font check skipped) on throwaway Paper 26.1.2, 26.2 and 26.3. It hasn't been seen in a real game client. 0.5.2 makes map mode show the coordinate line where BlueMap has no map, instead of nothing. It passed unit tests and the live `coordsonly` and `dimensions` groups (45 checks) on throwaway Paper 26.2; the full live suite wasn't rerun. 0.5.1 only drops a load-order entry that looped with Posse (unit tests and a server rehearsal on a copy of a live server). 0.5.0 passed the full live suite and the real-Posse test (8 checks) on throwaway Paper 26.3 (337 checks, the client font check skipped), 2026-11-25, and on 26.1.2 and 26.2 (337 each) just before the old share keys were dropped; the config change is covered by unit tests there. 0.3.0 passed a full test suite on live Paper 26.1.2, 26.2 and 26.3 servers with real BlueMap tiles, using a protocol bot. 0.4.1 (the share audience setting) passed it again on 26.3 only, 334 of 335 with the client font check skipped, plus the real Posse test. It hasn't been seen in a real game client yet. See [Testing](#testing).

- Requires Paper 26.1 or newer, Java 25, and a BlueMap version that matches your server (see below). Java Edition only. Paper 1.21.11 and older aren't supported.
- Works alongside other resource packs, because it never overrides a shader and only adds its own files.

| Server | BlueMap | Java |
| --- | --- | --- |
| Paper 26.1.2 | 5.20 or newer | 25 |
| Paper 26.2 | 5.22 or newer (skip 5.21) | 25 |
| Paper 26.3 | 5.24 or newer | 25 |

These minimums come from BlueMap's release notes. Only BlueMap 5.29 was tested, on all three. Paper's 26.1 line has no 26.1.0 build, and 26.1.1 only had alpha builds, so 26.1.2 is the one tested.

## Works with

**Requires**

BlueMap.

**Works with**

None of these are needed for BlueMapMini to work.

- **floodgate**: spots Bedrock players.
- **Posse**: adds player dots and shares.

**Required by**

Nothing requires it.

## Install

1. Put `BlueMapMini-<version>.jar` in `plugins/`, next to BlueMap.
2. Open port `8164` so players can download the pack, or set `pack.public-url` to host it elsewhere. Servers sharing a machine each need their own `pack.port`. `pack.bind` picks the address it listens on (empty means every address); `127.0.0.1` keeps it on the server's own machine, for when the pack reaches players another way.
3. Start the server. Settings are in `plugins/BlueMapMini/config.yml`.

If BlueMap stores its maps in SQL, set `tiles.source: http`.

### Optional plugins

BlueMap is the only plugin it needs. These change what it does when they're installed:

- **Posse** (0.12.0 or newer): player dots and shares follow Posse's chat circles. Posse loads after BlueMapMini. Without it, dots follow `players.audience` and shares follow `share.audience`. See [Player dots](#player-dots) and [Sharing coordinates](#sharing-coordinates).
- **Floodgate:** spots Bedrock players, who can't use the pack, so they get no map. Without it, a Bedrock player joining through Geyser is treated like anyone else and sent the pack.
- **BlueMapAuth** isn't read by BlueMapMini. It guards BlueMap's web map, and the minimap is drawn in game from BlueMap's tiles without going through it.

With neither Posse nor BlueMapAuth installed, the minimap shows what BlueMap shows, with every player in your world as a dot, because `players.audience: world` is the default.

## Commands

| Command | What it does |
| --- | --- |
| `/map` | Opens or closes the fullscreen map, if the server has switched it on with `fullscreen.enabled: true`. Sneak + F does the same. It's off by default, and then `/map`, `/map zoom` and Sneak + F only say so in chat. |
| `/map zoom <n\|in\|out>` | Sets the fullscreen zoom. |
| `/hud`, `/hud on`, `/hud off` | Toggles the minimap. The choice is saved per player. |
| `/hud zoom` | Shows your minimap zoom and how many blocks it covers, with buttons to zoom in and out. |
| `/hud zoom <n\|in\|out>` | Sets the zoom: 1, 2, 4, 8, 16, 32 or 64. See [Zoom and detail](#zoom-and-detail). The choice is saved per player. |
| `/hud size small\|medium\|large` | Sets the size to 24, 32 or 40 cells. |
| `/hud offset <x> <y>` | Moves what's showing, centered on x, in GUI pixels from top center. The minimap and the coordinates-only line each keep their own place, so moving one leaves the other where it was. |
| `/hud corner left\|right\|center` | Moves what's showing to a rough preset position. In coordinates-only mode, `right` puts the line back on its starting place, with its right end fixed. |
| `/hud hide\|show coords\|players\|markers\|clock` | Toggles one part of the map. Coordinates show X, Y, Z and facing; the clock adds the in-game time after them. |
| `/hud share` | Asks who to send your coordinates to: tick people in a dialog, or send to everyone you can. |
| `/hud share <names>`, `/hud share everyone` | The same without the dialog. Names are separated by spaces or commas. |
| `/hud hide\|show shares` | Stops or restarts receiving coordinates other players share. |
| `/hud theme`, `/hud theme <name>\|default` | Lists the themes, with yours marked and each one clickable, or switches to one. `default` goes back to the server's. The choice is saved per player. |
| `/hud mode coords\|map` | `coords` shows only the X, Y, Z and facing line, in the same bar, and works in worlds BlueMap doesn't map. `map` brings the minimap back, and where BlueMap has no map it shows the coordinate line instead (unless you've hidden coordinates with `/hud hide coords`). Both turn the HUD on, and `/hud mode` alone says which one you have. New players start in `hud.default-mode`, which is `map` unless the config says `coords`. |
| `/bluemapmini help` | Shows help. |
| `/bluemapmini reload` | Reloads the config, and re-sends the pack if it changed. |
| `/bluemapmini debug` | Shows cache sizes, build times and update sizes. |
| `/bluemapmini debug dump` | Writes your view to a PNG to compare with BlueMap. |
| `/bluemapmini debug pattern` | Shows a test pattern. |
| `/bluemapmini pack export` | Shows where the pack zip is, its SHA-1, and the address players are sent. |

If another plugin owns a name, BlueMapMini backs off: `/map` to `/worldmap`, then `/bluemapmini map`, and `/hud` to `/minimap`, then `/bluemapmini hud`. It logs which names it got. `/bluemapmini map`, `/bluemapmini hud`, `/bluemapmini:map` and `/bluemapmini:hud` always work. New names apply after a restart.

## Zoom and detail

A zoom level is the number of blocks one cell of a whole-cell map covers, and a medium map is 32 of those cells across. New players start at `hud.zoom`, which is 2.

With `hud.sharp: true`, the default, the map draws twice as many cells each way, each half as wide, so it's the same size on screen and shows the same ground, in more detail. With the default `hud.cell-pixels: 2`, a medium map is 64 GUI pixels wide:

| Zoom | A medium map shows | Each GUI pixel is |
| --- | --- | --- |
| 1 | 32 blocks across | half a block: each block is 2 by 2 pixels |
| 2 | 64 blocks across | one block. The sharpest the map draws. |
| 4 | 128 blocks across | 2 by 2 blocks, averaged |
| 8 to 64 | 256 to 2048 blocks across | a sample of BlueMap's coarser tiles |

Small and large maps show three quarters and five quarters as much.

**Zoom 2 is as sharp as it gets.** BlueMap's low-res tiles store one color per block at their finest level, and its high-res tiles are 3D models this plugin can't read, so there's nothing finer to show. A font glyph can't be narrower than one GUI pixel either, which is 3 by 3 screen pixels at GUI scale 3. Drawing finer than that would need a different resource pack design.

**What it costs.** A sharp map has four times as many cells, so each update is bigger: about 2.2 KB compressed on average for a medium map walking over generated terrain at zoom 2, against 1.3 KB with whole cells, and up to 2.6 KB. Building one takes well under a millisecond. At zoom 2 a sharp map also changes every block a player walks, where a whole-cell map changes every 2 blocks, but updates stay capped at 4 a second. `hud.sharp: false` brings back whole cells. It needs an even `hud.cell-pixels`; with an odd one the map uses whole cells and the console says so.

## Permissions

| Permission | Default | Allows |
| --- | --- | --- |
| `bluemapmini.use` | everyone | Seeing the map at all. Removing it hides everything for that group. |
| `bluemapmini.fullscreen` | everyone | The fullscreen map, once `fullscreen.enabled` is true. |
| `bluemapmini.seeplayers` | everyone | Other players on the map. `players.audience` can narrow who shows up. |
| `bluemapmini.share.send` | everyone | Sharing your coordinates with `/hud share`. |
| `bluemapmini.share.receive` | everyone | Receiving coordinates other players share. |
| `bluemapmini.admin` | ops | `/bluemapmini reload`, `debug` and `pack`. |

## Themes and the clock

A theme sets the HUD's colors, the plate behind the coordinates and the look of the clock. Four are built in:

| Theme | Looks like |
| --- | --- |
| `classic` | Today's look: white numbers on a dark plate, with a plain sun and moon. The default. |
| `desert` | A warm plate and a dune with a cactus, as the sun rises, crosses the sky and sets, and the moon follows. |
| `galaxy` | A deep purple plate and a small sun on a planet's orbit, read like a clock face with noon at the top. |
| `high-contrast` | A solid black plate, white and yellow text and the plainest shapes, for low vision and bright screens. |

`hud.theme` in `config.yml` picks the one new players get. Players choose their own with `/hud theme <name>`. Every theme is in the pack, so switching needs no new download.

The clock follows the coordinates as a small picture and 24-hour time, such as `18:30`. It changes every `hud.clock.step-minutes` in-game minutes, 5 by default, and its digits are fixed-width, so the line never shifts. It's hidden where time stands still, such as the Nether and the End. `hud.clock.enabled: false` turns it off for everyone, and `/hud hide clock` for one player.

**Your own theme.** Copy one of the files in [`src/main/resources/themes`](src/main/resources/themes) into `plugins/BlueMapMini/themes/`, rename it (lowercase, such as `ocean.json`), change it, and run `/bluemapmini reload`. A file with a built-in theme's name replaces it. The file holds:

- `name`: the name players see.
- `colors`: `text`, `facing`, `time` and `legend` for text, `plate` for the plate, and `self`, `player`, `poi`, `death` and `north` for the map's icons. Each is `#RRGGBB`.
- `plate-opacity`: from 26 to 255. 255 is solid.
- `clock.palette`: one character per color. `.` is transparent.
- `clock.frames`: 1 to 24 pictures, 9 rows of 9 characters each. They share the day evenly from 00:00, so 8 frames change every 3 hours.

Up to 8 themes fit in the pack. Every built-in theme passes the same readability test, and the plugin warns about one of yours that doesn't. Text needs a WCAG contrast of 4.5:1 against the plate, and three quarters of each clock picture needs 3:1. Both are checked over ten backgrounds from white to black, including the brightest pure colors. A theme that fails still loads, so you can fix it.

## Player dots

The map shows other players in your world within `players.radius` blocks (512 by default) as dots, with arrows at the edge for those farther off the minimap. Players you can't see stay off it: vanished, spectating, invisible and hidden in BlueMap. `players.audience` decides who else is left out:

- `world`: nobody. This is the default, and it only applies on a server without Posse.
- `posse`: everyone who doesn't share a Posse circle with you, unless you or they have `posse.bypass`. Needs Posse 0.12.0 or newer.

**With Posse installed, dots follow Posse whatever `players.audience` says.** A missing setting, `world` and any bad value all count as `posse`, even while Posse is disabled or failing, in which case nobody gets a dot. **A Posse jar that fails to load counts as installed**, so a broken Posse turns dots and shares off and doesn't open them to everyone. BlueMapMini looks in the plugins folder for a jar whose plugin file is named Posse, or, if the jar can't be read, whose file name starts with `posse`. The console names the jar and says to fix or remove it. Only a plugins folder with no Posse jar at all counts as no Posse. The console says at startup which rule is in effect and why. There's no setting to turn this off.

**No circles means no dots.** If Posse is installed and has no circles set up, nobody is shown on anyone's map. A player with `posse.bypass` still sees everyone, but isn't shown to others. A player who opens the fullscreen map or runs `/hud show players` is told that the server hasn't set up player circles.

**Dots follow circles only.** Chat also reaches players in the same world, unless that world is circle-only. Dots don't: two players in different circles never see each other's dots in any world, apart from the `posse.bypass` case above.

With `posse`, **no dots are shown** while Posse is missing, disabled, paused, older than 0.12.0 or failing a check. Any other value counts as `posse`, and so does a `config.yml` that's invalid, empty or unreadable. The console says why. When Posse can't be asked, it also warns at most once a minute, and a player who opens the fullscreen map, or runs `/hud show players` or `/hud` with the map hidden, is told that other players aren't shown. A Posse that can't say whether circles are set up (older than 0.12.0) is reported in the console once, with a line saying to update it. A paused Posse answers no, so dots are hidden without those messages, and Posse reports the pause itself.

**Typos count as `posse` too.** Any key that looks like `audience` and isn't `players.audience` or `share.audience` makes the dots follow Posse, even if `players.audience` also says `world`. That covers an `audience:` line at the left edge, spellings such as `audiance` or `Audience`, and an `audience` in the wrong section. A setting written twice does the same. Other unknown keys under `players:` get a warning and change nothing. The spelling check allows up to two wrong letters, so a very mangled key under `players:` only gets the warning, and a mistyped section name with a mistyped key far from `audience` isn't noticed.

A `config.yml` from before 0.5.3 doesn't have the key and stays `world`. To turn the filter on, add `audience: posse` under `players:`, run `/bluemapmini reload`, and check that the console says `Player dots: only players Posse's circles allow.` with no warning just above or below it.

This setting covers BlueMapMini's in-game map only. BlueMap's web map has its own player settings.

**POI markers aren't filtered by it.** Markers other plugins add to BlueMap, such as homes, claims or shops, show on every player's map whatever `players.audience` says. If a marker set gives away where someone is, add its ID to `markers.exclude`, or list only the sets you want in `markers.include`.

## Sharing coordinates

`/hud share` sends your current coordinates to people you choose, as a chat message with the coordinates and the dimension, such as `Alex shared where they are: 120 64 -35 in the Overworld`. Clicking the numbers copies them. Nothing is shared unless a player asks, and there's no teleport link.

- **Who can receive:** set by `share.audience`, which is `off` by default, so nothing can be shared until an admin picks one:
  - `posse`: whoever Posse's player groups allow, the same as chat. Needs Posse 0.12.0 or newer. Without it, sharing stays off and the console says why.
  - `posse-world-group`: players in the same world group whom Posse's groups also allow. Needs Posse 0.12.0 or newer.
  - `world`: players in the same world.
  - `world-group`: players in the same world, counting its `_nether` and `_the_end` as the same world.
  - `server`: anyone online.

  In the two Posse modes BlueMapMini asks Posse itself, before anything else runs: the sender must be allowed to chat where they are, and each receiver must be someone Posse lets their chat reach and who is on the sender's player list. If Posse is missing, disabled, too old or its check fails, nobody gets the share, the sender is told sharing is off for now, and the console says why. The dialog, Tab and `/hud share <name>` offer only those players, and the dialog's "Send to everyone here" counts only them.

  In every mode a receiver must be able to see the sender, have `bluemapmini.share.receive`, and not have turned shares off with `/hud hide shares`. An unknown value counts as `off`. **With Posse installed, sharing needs circles in every mode but `off`, and Posse has the last word in every mode:** the dialog and Tab list only players Posse lets the sender reach, and a share event listener can't add anyone. A Posse jar that failed to load counts as installed here too, so sharing is off until it's fixed or removed. If Posse has no circles set up, every share is refused with "Sharing coordinates is off on this server until player circles are set up.", and the console says why. A Posse older than 0.12.0, or one that isn't answering, turns sharing off in every mode. A config with no `share.audience` is `off`; the older `enabled`, `candidates` and `require-*` keys aren't read.
- **Feedback:** the sender is told who got their coordinates. A name that didn't get them gets one answer, `Not sent to Sam: they're offline or can't get your coordinates right now.`, whether Sam is offline, hidden, outside the sender's groups or has shares turned off, so the answer never tells anyone who is online. Names come back as they were typed.
- **Limits:** a player waits `share.cooldown-seconds` (30 by default) between shares, and each share is logged to the console.

**Your server's own rules.** BlueMapMini fires `com.extantape.bluemapmini.api.CoordinateShareEvent` on the main thread before each share. It carries the sender, the world, the block coordinates and a mutable set of recipients. A plugin can remove recipients, for example to match who may chat with whom, or cancel the share. In the `server` mode, recipients start as everyone online, so such a plugin can follow rules that reach across worlds. In the Posse modes, and in every mode while Posse is installed, they start as only the players Posse already allowed, and the event can only take players away: anyone a listener adds is dropped. If the event can't be fired, nothing is sent. To build against it, depend on BlueMapMini as a server dependency with `join-classpath: true` in your `paper-plugin.yml`.

## Resource packs

The plugin sends its pack alongside any others using the multi-pack API, and players don't see a map until their client confirms it loaded. With `pack.required`, a player who declines the pack is kicked with `pack.kick-message`. A download that fails never kicks: the player plays without the map and is told why, admins are warned, and the pack is offered again when they change worlds or rejoin. Its only file outside its own namespace is a transparent boss bar texture, in pink by default. If another pack restyles that color, set `pack.boss-bar-color` to one it leaves alone.

**Using it with Magic.** Magic sends its pack with Bukkit's older one-pack method, which clears every other server pack. BlueMapMini re-sends its pack once when that happens, but it's better to stop the conflict. In `plugins/Magic/config.yml` set `resource_pack: ""`, then add Magic's pack to your main pack.

**Hosting it elsewhere.** Set `pack.public-url` to where you upload `plugins/BlueMapMini/pack/bluemapmini-pack.zip`. Upload it unchanged, because re-zipping changes its SHA-1 and clients reject a pack whose hash doesn't match. `{sha1}` in the address is replaced with the pack's hash, such as `https://example.com/packs/{sha1}.zip`, so the address changes whenever the pack does. The same settings and plugin version always build the same hash. On startup and `/bluemapmini reload` the plugin downloads the address once in the background and warns, with both hashes, if it isn't the current pack. It never blocks startup. If the server can't reach the address but players can, set `pack.verify-public-url: false`. `/bluemapmini pack export` shows the path, the hash and the address players are sent.

**Using a merged pack.** Set `pack.send: false`, run `/bluemapmini pack export`, and merge that zip into your server's pack. On startup the plugin warns if its files are missing.

**Custom icons.** Put 9x9 PNGs in `plugins/BlueMapMini/icons/` and run `/bluemapmini reload`. The names are `arrow_00.png` to `arrow_15.png` (clockwise from north), `player.png`, `poi.png`, `death.png` and `north.png`. Draw them in white, because the plugin tints them.

## Known limits

- **Screen position:** The minimap starts at top center with `hud.offset-y: 4`. Its top edge sits 15 GUI pixels below the top of the screen. For new players, the coordinates-only line and clock have 4 GUI pixels of extra space above them (`hud.coords-offset-y: 4`). The right end sits 197 GUI pixels right of center (`hud.coords-right-edge: 197`). At 1280x720 with GUI scale 3, the right edge is 213 GUI pixels from center, leaving a 16 GUI pixel margin. Longer coordinates grow to the left and fit up to the world border's 8-digit coordinates at that size, at 1920x1080 with GUI scale 4, and at smaller scales. Saved positions and server settings are kept. Pinned lines still follow an explicitly configured right edge. A player who moves the line with `/hud offset` gets it centered where they put it. A long line there can grow past the edge. `/hud corner right` restores the server's right edge and vertical offset. Of these position settings, only `hud.max-offset-y` rebuilds the resource pack. Nobody has checked the new placement in a real game client.
- **Other boss bars:** the minimap hides for Adventure boss bars, registered Bukkit bars and the Wither and Ender Dragon. A bar made with Bukkit's unregistered `createBossBar` can't be detected, so the minimap stays up and the two share the screen.
- **Clock:** it shows the in-game time of the world you're in, in steps of `hud.clock.step-minutes`. It doesn't show in worlds where time stands still: the Nether, the End, and any world with the `advance_time` game rule off, such as the Waycave's cave.
- **Coordinates:** the coordinate line is part of the minimap, so it hides whenever the minimap does, including during boss fights and with `/hud off`. Where BlueMap has no map, both modes show the coordinate line alone, with the same rules. In map mode `/hud hide coords` keeps it hidden there too, and when a map appears later, or the player walks into a world with one, the minimap comes back without a restart (BlueMapMini checks a mapless world again every 10 seconds). The fullscreen map always shows it.
- **Vertical position:** `/hud offset y` moves in whole map cells, up to `hud.max-offset-y`. With the sharp map a cell is 1 GUI pixel at the default cell size.
- **Fullscreen map:** off by default since 0.7.0, because at its size it's too coarse to help. `fullscreen.enabled: true` turns it back on. While it's off, the resource pack still carries its font, so turning it on needs no new download.
- **Detail:** one block per GUI pixel at most. See [Zoom and detail](#zoom-and-detail).
- **Action bar mode:** the map sits above the hotbar and can flicker if another plugin also uses the action bar. The fullscreen map still uses a boss bar.
- **Other pink boss bars:** the pack makes one boss bar color transparent, so another plugin's bar in that color disappears too. Choose a color with `pack.boss-bar-color` that nothing else uses.
- **Repeated pack wipes:** the pack is re-sent once per session. If another plugin clears packs again, the map stays hidden for that player until they rejoin. This is what stops two plugins fighting in a loop.
- **Bedrock players:** Geyser and Floodgate players don't get a map, because they can't use the pack.
- **BlueMap's web map:** `players.audience` doesn't change what BlueMap's own web map shows. Set that in BlueMap.

## How it works

Each map cell is one or more characters in a generated font, colored with hex text color and with the shadow turned off, so a whole map is a single text component shown as a boss bar title. Colors come from BlueMap's low-res tiles, which are shrunk once and cached in 64x64 cell chunks by two background threads.

Every 5 ticks the main thread copies each player's state, and background threads compare it with the last frame. If nothing visible changed, nothing is sent. The clock counts as a change once per step.

Measured in the test suite on a synthetic map:

| Measurement | Result | Budget |
| --- | --- | --- |
| Minimap frame build | about 40 µs | 1 ms |
| Minimap update, 32x32 with 20 players, compressed | about 1.7 KB | 5 KB |
| Fullscreen update, 96x54, compressed | about 4.5 KB | none |

Real terrain has more color variation than the test map, so expect larger updates in play. `/bluemapmini debug` reports sizes before compression.

## Testing

`./gradlew build` compiles against the Paper 26.1.2 API, the oldest supported, and runs the tests. They include a simulated client that loads the generated pack and draws frames using the font rules read from the Minecraft 26.3 client: glyph advance, the `ascent <= height` check and text centering. It checks that every map cell lands on the right pixels and that no frame drifts.

The plugin has also been tested on live Paper 26.1.2, 26.2 and 26.3 servers with BlueMap 5.29. A protocol bot played the client. It speaks the 1.21.11 protocol and joined through ViaBackwards, so the packets were translated rather than sent by a real 26.x client. Every frame it received was decoded and compared cell by cell with BlueMap's tile files on disk.

The live tests are in [`test/live`](test/live/README.md), with what they cover and what's simulated. `test/live/run.sh` builds a throwaway server, runs them and deletes it. The lists below come from earlier releases. `players.audience` and the Posse share checks are covered by the live `posse` test and [docs/test-audit.md](docs/test-audit.md).

**Passed on all three servers:**

- **Map accuracy:** every zoom level, every size, all three dimensions, negative coordinates, unrendered areas and the fullscreen map. Re-rendered tiles reach the HUD within the refresh time.
- **Icons and text:** the X, Y, Z and facing readout, heading arrows at all 8 compass points, player dots, POI markers and labels (including accents, CJK and very long labels), edge arrows, the death point and coordinates.
- **Clock:** the right time and picture at noon, dusk, midnight and sunrise, nothing new sent inside a step, the line never moving as the time changes, `/hud hide clock`, no clock in the Nether, and the minimap and fullscreen map.
- **Themes:** every theme's clock, plate and colors, the same size line in each, `/hud theme` listing and switching, saved choices, the server's default, unknown names, and a server's own theme loading, failing to parse, or warned as hard to read.
- **Sharing:** one person, everyone in the world group (the Nether included, another world not), players who turned shares off, the send and receive permissions, players hidden from the sender, a rules plugin removing a recipient or canceling the share, `server` reaching another world, the cooldown, `share.audience: off`, the same answer for an offline name and a hidden one, and the dialog's contents.
- **One boss bar:** the map and coordinates share a single bar. A second never appeared through every `/hud` option, fullscreen, sneak + F, reloads, pack re-sends, auto-hide and a full `/reload`.
- **Hiding:** vanish, `hidePlayer`, spectators, invisibility, players hidden in BlueMap, the radius, other dimensions, permissions, other boss bars, the Wither, the Ender Dragon and every `auto-hide` setting.
- **Updates:** nothing is sent while idle apart from each clock step, and at most 4 updates a second otherwise.
- **Pack handling:** required, optional and declined packs, failed downloads (no kick, a message, an admin warning and a retry on world change), `host`, `public-url` with and without `{sha1}`, the hosted-pack check (matching, stale, missing, unreachable, never answering, invalid and turned off), `send: false`, bar colors, custom icons, and another plugin wiping packs with the old one-pack method.
- **Life cycle:** `/bluemapmini reload`, `/bluemap reload`, a full `/reload`, server restarts, saved settings and quick join/quits.
- **Bad data:** corrupt tiles, a wrong web root, an unreachable webserver and the far edge of the world.
- **Other setups:** the action bar channel, the HTTP source, and command back-off from another plugin's `plugin.yml` commands.

**Also passed:**

- **SQL storage:** on 26.3, tiles held in SQLite through the HTTP source matched the same world rendered to files on all 1024 cells.
- **Startup:** BlueMap loaded on all 8 of 8 restarts of a 26.3 server with BlueMapMini installed.
- **Game code:** the Minecraft 26.1.2, 26.2 and 26.3 client code loads the generated pack and fonts, with the game's advances matching this project's for all 18,944 glyphs, the clock pictures and fixed-width time digits included. The 26.1, 26.1.1 and 26.1.2 clients all use resource pack format 84, the pack's minimum.

**20 moving players, one minute, on real terrain.** 26.3 is this release, with themes and the clock; 26.1.2 and 26.2 were measured on the build just before them:

| Measurement | Paper 26.1.2 | Paper 26.2 | Paper 26.3 | Budget |
| --- | --- | --- | --- | --- |
| Average frame build | 73 µs | 84 µs | 63 µs | 1 ms |
| Update size, compressed (95th percentile) | 2.3 KB | 2.3 KB | 2.1 KB | 5 KB |
| Largest update, compressed | 2.6 KB | 2.6 KB | 2.2 KB | none |
| Server tick | 12.1 ms | 11.5 ms | 7.6 ms | 50 ms |

These ran on a shared machine with other test servers running, so tick times vary with its load. One 26.3 run, with the machine's load average at 55, dropped to 18.9 TPS while its tick stayed at 18 ms; a rerun at lower load held 20 TPS.

**Not tested yet:**

- A real game client: how the map actually looks, the invisible boss bar, icons drawing over the map, GUI scales and screen widths, and Sodium and Iris with a shader pack.
- The real Magic plugin. Its pack call was simulated with the same Bukkit method it uses.
- Pressing the `/hud share` dialog's buttons. The bot checks the dialog it's sent, but can't click one. The buttons run the same code as `/hud share <names>` and `/hud share everyone`, which are tested.
- ZigZag loaded alongside the pack in a client. It overlaps only on the pink boss bar textures, which this pack replaces.
- A Bedrock join, including Floodgate detection through `paper-plugin.yml`'s classpath sharing, MySQL or PostgreSQL storage, and back-off from another plugin's Brigadier commands.

To check a real client, join as an op and run `/bluemapmini debug pattern`. You should see a sharp color gradient with a white border and no bar behind it.

## Building

```bash
./gradlew build
```

The jar is written to `build/libs/`. Java 25 is needed to build and run it. It's a Paper plugin (`paper-plugin.yml`), so it won't load on Spigot. [docs/26x-audit.md](docs/26x-audit.md) records what changed when 1.21.11 support was dropped.

## License

GPL 3.0 only (GPL-3.0-only). Copyright (C) 2026 EXTANT APE. See [LICENSE](LICENSE) and [NOTICE](NOTICE). Releases before this change were MIT and stay MIT.

### What this means for you

A plain summary, not the license itself. The LICENSE file is what counts.

- **Players and server owners:** use it for anything, free, including on a public or paid server. Running it for other people doesn't mean you have to share anything.
- **If you change it for yourself:** go ahead. Changes you keep to yourself stay yours.
- **If you share or sell a copy, changed or not:** give everyone who gets it the full source code under GPL 3.0, and keep the copyright and license notices.
- **If you build it into your own plugin and share that:** your whole plugin has to be GPL 3.0 too.
- **Businesses:** you can use it freely, but you can't ship a closed version.
