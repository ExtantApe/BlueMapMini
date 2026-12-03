// BlueMapMini with the real Posse (0.11.3 or newer): shares follow chat, and with players.audience: posse, player
// dots follow circles only, so two players in different circles never see each other's dots, even in a shared world.
// Without Posse, sharing is off and there are no dots, never an unfiltered list, and a server without chat rules can
// choose another audience, such as server or world. Dots are read from the map each bot is actually sent.
// From Posse 0.11.4, disabling Posse while the server runs shuts the server down; that path is checked instead of the
// dots, since nobody is left to be sent any. With an older Posse jar as well (0.11.0 to 0.11.2, no circles-only
// check), it checks that nobody is a dot and the console asks for an update once, naming nobody.
// Usage: node posse.js <dir> <jar> <port> <posseJar> [olderPosseJar], <dir> and <jar> relative to the work folder.
const { Server, Bot, Pack, gridOf, iconCell, decodeFrame, check, skip, section, summary, sleep, until } = require('./lib.js');
const fs = require('fs');
const [dir, jar, portS, newJar, oldJar] = process.argv.slice(2);
const port = +portS;
const s = new Server(dir, jar, port);
const installed = s.path('plugins', 'Posse.jar');

// Made-up circles. For shares the overworld is circle-only, so only circles decide who receives one. For dots it
// isn't: chat then reaches everyone in the world, and the dots must still follow the circles.
// presence: reach takes players off each other's player list unless chat reaches between them, as a kids' server would.
const SHARE_CONFIG = 'circles: [red, blue]\ncircle-only-worlds: [world]\npresence: reach\n';
const DOTS_CONFIG = 'circles: [red, blue]\n';
const MEMBERS = [['Tester', 'red'], ['Alex', 'red'], ['Blair', 'blue']]; // Casey is in no circle.

async function say(bot, command, pattern) {
  const from = bot.chat.length;
  bot.say(command);
  return until(() => bot.chat.slice(from).find((line) => pattern.test(line)), 5000);
}
const heard = (bot, from) => bot.chat.slice(from).some((m) => /shared where they are/.test(m));

// Who is where, so a dot can be told apart: east of Tester is red like Tester, west is blue, south has no circle.
const SPOTS = { Tester: [0, 0], Alex: [8, 0], Blair: [-8, 0], Casey: [0, 8] };
const PLAYER_ICON = 16;
const OFF_WARNING = /Player dots are off: players\.audience follows Posse, and Posse isn't answering/;

async function gather(bots) {
  for (const n of Object.keys(bots)) { s.cmd(`tp ${n} ${SPOTS[n][0]} 120 ${SPOTS[n][1]} 180 0`); await sleep(100); }
  await sleep(1200);
}

/** The dots on this bot's map, as cells east and south of the middle, or null if it isn't being sent a map. */
function dotsOf(bot, step = 2) {
  if (!bot.packBytes) return null;
  bot.pk = bot.pk || new Pack(bot.packBytes);
  const frame = bot.hudFrame(bot.pk), grid = frame && gridOf(frame, step);
  if (!grid) return null;
  return frame.icons.filter((i) => i.icon === PLAYER_ICON).map((i) => {
    const cell = iconCell(i, grid);
    return { east: cell.x - grid.cols / 2, south: cell.z - grid.rows / 2 };
  });
}

/** Passes only if the bot is sent a map, its dots come to match, and they still match for 1.5 more seconds. */
async function checkDots(name, bot, matches, step = 2) {
  const ok = () => { const d = dotsOf(bot, step); return d !== null && matches(d); };
  let held = !!(await until(ok, 8000, 100));
  for (let i = 0; held && i < 15; i++) { await sleep(100); held = ok(); }
  return check(name, held, JSON.stringify(dotsOf(bot, step)));
}
const none = (d) => d.length === 0;
const onlyTheEastOne = (d) => d.length === 1 && d[0].east > 1;
const count = (n) => (d) => d.length === n;

/**
 * Whether Tab offers nothing for {@code text}. Paper sends no answer when there's nothing to suggest, so silence counts
 * only right after the same bot got a real answer for {@code control}.
 */
async function offersNothing(bot, text, control = '/hud sh') {
  const ok = await bot.suggest(control);
  if (!Array.isArray(ok) || ok.length === 0) return `control ${control} got ${JSON.stringify(ok)}`;
  const got = await bot.suggest(text);
  return got === null || (Array.isArray(got) && got.length === 0) ? true : JSON.stringify(got);
}

/**
 * The most player dots in the map this bot had at frame number {@code from} (its last readable frame before then) and
 * in every map frame after. Null if the bot has no pack or no readable frame in that span, so a missing map can't
 * pass for a map with no dots.
 */
function mostDotsSince(bot, from) {
  if (!bot.packBytes) return null;
  bot.pk = bot.pk || new Pack(bot.packBytes);
  const read = (f) => { const d = f.title && decodeFrame(f.title, bot.pk); return d && !d.empty ? d : null; };
  let start = from;
  for (let i = Math.min(from, bot.frames.length) - 1; i >= 0; i--) if (read(bot.frames[i])) { start = i; break; }
  let most = null;
  for (const f of bot.frames.slice(start)) {
    const d = read(f);
    if (d) most = Math.max(most ?? 0, d.icons.filter((i) => i.icon === PLAYER_ICON).length);
  }
  return most;
}

/** Stops the server, or just forgets it if it already stopped by itself. */
async function stopOrForget() {
  if (s.proc && s.proc.exitCode !== null) { s.proc = null; await sleep(500); return; }
  await s.stop();
}

async function reloadWith(edits) {
  s.setConfig(edits);
  const mark = s.mark();
  s.cmd('bluemapmini reload');
  await s.waitLog(/Player dots: /, 20000, mark);
  await sleep(1500);
  return mark;
}

async function giveCircles() {
  for (const [who, circle] of MEMBERS) s.cmd(`bmt perm ${who} posse.circle.${circle} true`);
  await sleep(800);
}

async function joinAll(names) {
  const bots = {};
  for (const n of names) {
    bots[n] = new Bot(n, port);
    await Promise.race([bots[n].spawned, sleep(20000)]);
    await until(() => bots[n].packBytes, 8000);
    await sleep(300);
  }
  return bots;
}

(async () => {
  let bots = {};
  try {
    section('BlueMapMini with Posse: shares follow chat');
    fs.copyFileSync(newJar, installed);
    fs.mkdirSync(s.path('plugins', 'Posse'), { recursive: true });
    fs.writeFileSync(s.path('plugins', 'Posse', 'config.yml'), SHARE_CONFIG);
    s.setConfig({ 'share.audience': 'posse', 'players.audience': 'posse', 'share.cooldown-seconds': 0 });
    await s.start(); await sleep(4000);
    check('The log says dots follow Posse, with no warning', /Player dots: only players Posse's circles allow\./.test(s.log) && !OFF_WARNING.test(s.log));
    const posseVersion = (s.log.match(/Enabling Posse v(\S+)/) || [])[1];
    check('The real Posse jar is running, with the circles-only check', !!posseVersion && !/has no circles-only check/.test(s.log), posseVersion);
    check('Posse found BlueMapMini\'s share event', /BlueMapMini found: coordinate shares follow the same rules as chat/.test(s.log));
    bots = await joinAll(['Tester', 'Alex', 'Blair', 'Casey']);
    await giveCircles();
    await sleep(2500); // presence: reach relists circle-mates every two seconds, and a share follows the list.
    let marks = Object.fromEntries(Object.entries(bots).map(([n, b]) => [n, b.chat.length]));
    const sent = await say(bots.Tester, '/hud share everyone', /Sent your coordinates|weren't sent|can receive/);
    await sleep(600);
    check('A share reaches the sender\'s circle', heard(bots.Alex, marks.Alex), sent);
    check('and nobody outside it', !heard(bots.Blair, marks.Blair) && !heard(bots.Casey, marks.Casey), sent);
    marks = Object.fromEntries(Object.entries(bots).map(([n, b]) => [n, b.chat.length]));
    const lonely = await say(bots.Casey, '/hud share everyone', /Sent your coordinates|weren't sent|can receive|can't/);
    await sleep(600);
    check('Someone with no circle in a circle-only world sends nothing', !Object.entries(bots).some(([n, b]) => n !== 'Casey' && heard(b, marks[n])), lonely);

    section('Shares name and count nobody Posse keeps off the sender\'s player list (K997)');
    await sleep(2500); // Posse lists and unlists every two seconds.
    const dialogs = [];
    bots.Tester.bot._client.on('show_dialog', (p) => dialogs.push(p));
    bots.Tester.say('/hud share');
    await until(() => dialogs.length > 0, 5000);
    let dump = JSON.stringify(dialogs[0] || null);
    check('The share dialog lists the circle-mate', dialogs.length === 1 && /Alex/.test(dump), dump.slice(0, 300));
    check('and nobody outside the circle', !/Blair|Casey/.test(dump));
    check('and its Everyone button counts only who it may reach', /Send to everyone here \(1\)/.test(dump) && (dump.match(/minecraft:boolean/g) || []).length === 1);
    let tab = await bots.Tester.suggest('/hud share ');
    check('Tab offers the circle-mate and nobody else', Array.isArray(tab) && tab.includes('Alex') && !tab.some((n) => /Blair|Casey/.test(n)), JSON.stringify(tab));
    let silent = await offersNothing(bots.Tester, '/hud share Bl', '/hud share Al');
    check('even with the name half typed', silent === true, silent);
    marks = Object.fromEntries(Object.entries(bots).map(([n, b]) => [n, b.chat.length]));
    const hiddenAnswer = await say(bots.Tester, '/hud share Blair', /^Not sent|^Sent your/);
    const offlineAnswer = await say(bots.Tester, '/hud share Zed', /^Not sent|^Sent your/);
    check('Naming someone Posse hides gets the answer a name nobody online has gets', !!hiddenAnswer && offlineAnswer === hiddenAnswer.replace('Blair', 'Zed'), `${hiddenAnswer} | ${offlineAnswer}`);
    check('and they hear nothing', !heard(bots.Blair, marks.Blair));

    // A player chat could reach who is still off the sender's list. Posse always lists such a player itself, so the
    // test helper unlists them every tick. Being on the list must count as much as Posse's answer.
    await s.run('bmt unlist Tester Alex on', /BMT unlist on listed=false/, 5000);
    dialogs.length = 0;
    marks = Object.fromEntries(Object.entries(bots).map(([n, b]) => [n, b.chat.length]));
    const nobody = await say(bots.Tester, '/hud share', /nobody you can share|^Sent your/);
    await sleep(500);
    check('Unlisted: no dialog, and the sender is told there is nobody', dialogs.length === 0 && !!nobody, nobody);
    silent = await offersNothing(bots.Tester, '/hud share ');
    check('Unlisted: Tab offers nobody, not even everyone', silent === true, silent);
    const unlistedAnswer = await say(bots.Tester, '/hud share Alex', /^Not sent|^Sent your/);
    check('Unlisted: naming them gets the offline answer', !!unlistedAnswer && offlineAnswer === unlistedAnswer.replace('Alex', 'Zed'), unlistedAnswer);
    await say(bots.Tester, '/hud share everyone', /nobody you can share|^Sent your/);
    await sleep(600);
    check('Unlisted: Everyone sends them nothing', !heard(bots.Alex, marks.Alex));
    await s.run('bmt unlist Tester Alex off', /BMT unlist off/, 5000);
    await sleep(300);
    const back = await say(bots.Tester, '/hud share Alex', /^Not sent|^Sent your/);
    await sleep(600);
    check('Control: listed again, the circle-mate gets it', /^Sent your coordinates .* Alex\./.test(back || '') && heard(bots.Alex, marks.Alex), back);

    // A sender Posse won't let speak is refused before any name is looked at.
    const refusedReal = await say(bots.Casey, '/hud share Alex', /can't share|^Not sent|^Sent your/);
    const refusedFake = await say(bots.Casey, '/hud share Zed', /can't share|^Not sent|^Sent your/);
    check('A sender who may not speak gets one refusal, the same for any name', /can't share your coordinates where you are/.test(refusedReal || '') && refusedReal === refusedFake, `${refusedReal} | ${refusedFake}`);
    silent = await offersNothing(bots.Casey, '/hud share ');
    check('and Tab offers them nobody', silent === true, silent);

    for (const b of Object.values(bots)) await b.cleanQuit();
    await s.stop();

    section('players.audience: posse, in a world that is not circle-only: dots follow the circles');
    fs.writeFileSync(s.path('plugins', 'Posse', 'config.yml'), DOTS_CONFIG);
    await s.start(); await sleep(4000);
    bots = await joinAll(['Tester', 'Alex', 'Blair', 'Casey']);
    await giveCircles();
    await gather(bots);
    const heardAt = bots.Blair.chat.length;
    bots.Tester.say('same world check');
    check('Control: chat from one circle reaches another circle in this world',
      !!(await until(() => bots.Blair.chat.slice(heardAt).find((line) => /same world check/.test(line)), 5000)));
    await checkDots('Tester is sent one dot, for the player in their circle', bots.Tester, onlyTheEastOne);
    await checkDots('Alex is sent one dot back', bots.Alex, (d) => d.length === 1 && d[0].east < -1);
    await checkDots('A player in another circle, in the same world, is sent no dots', bots.Blair, none);
    await checkDots('A player with no circle is sent no dots', bots.Casey, none);
    bots.Tester.say('/map'); await sleep(800);
    await checkDots('The fullscreen map has the same one dot', bots.Tester, (d) => d.length === 1 && d[0].east > 0, 3);
    bots.Tester.say('/map'); await sleep(800);
    // The control: with world, the other filters hide nobody here, so it's the Posse rule that did.
    await reloadWith({ 'players.audience': 'world' });
    await checkDots('Control: with world, Tester is sent all three dots', bots.Tester, count(3));
    let badMark = await reloadWith({ 'players.audience': 'everyone' });
    check('A bad value is reported', /players\.audience isn't world or posse, so player dots follow Posse/.test(s.since(badMark)));
    await checkDots('and counts as posse', bots.Tester, onlyTheEastOne);
    await reloadWith({ 'players.audience': 'posse' });
    await checkDots('Back on posse, one dot', bots.Tester, onlyTheEastOne);

    // A mistyped key, as an owner might leave it. Both forms must count as posse, even though they say world.
    const configFile = s.path('plugins', 'BlueMapMini', 'config.yml');
    const goodConfig = fs.readFileSync(configFile, 'utf8');
    const audienceLine = /^( +)audience: "posse"$/m;
    check('The config has the players.audience line the mistyped-key checks edit', audienceLine.test(goodConfig));
    for (const [what, replacement] of [
      ['A misspelled players.audience key', '$1audiance: "world"'],
      ['A misspelled key beside audience: world', '$1audience: "world"\n$1audiance: "world"'],
    ]) {
      fs.writeFileSync(configFile, goodConfig.replace(audienceLine, replacement));
      // Show every dot first, so one dot afterwards is the reload's doing.
      badMark = await reloadWith({});
      check(`${what} is reported`, /looks like players\.audience misspelled/.test(s.since(badMark)));
      await checkDots(`${what} counts as posse: one dot`, bots.Tester, onlyTheEastOne);
      await checkDots(`${what}: another circle still gets none`, bots.Blair, none);
    }
    fs.writeFileSync(configFile, goodConfig);
    await reloadWith({});

    // posse.bypass, both ways. Casey is in no circle and stands south of Tester.
    s.cmd('bmt perm Casey posse.bypass true');
    await sleep(800);
    await checkDots('With posse.bypass, a player with no circle sees all three dots', bots.Casey, count(3));
    await checkDots('and is seen by Tester, beside the circle-mate', bots.Tester,
      (d) => d.length === 2 && d.some((x) => x.east > 1) && d.some((x) => x.south > 1 && Math.abs(x.east) <= 1));
    await checkDots('and by another circle, which sees nobody else', bots.Blair,
      (d) => d.length === 1 && d[0].east > 1 && d[0].south > 1);
    s.cmd('bmt perm Casey posse.bypass false');
    await sleep(800);
    await checkDots('Without posse.bypass again, Casey is sent no dots', bots.Casey, none);
    await checkDots('and Tester is back to one', bots.Tester, onlyTheEastOne);

    // No circles set up in Posse: its rules are off, so every dot shows.
    const posseConfig = s.path('plugins', 'Posse', 'config.yml');
    const posseReload = async (text) => {
      fs.writeFileSync(posseConfig, text);
      const from = s.mark();
      await s.run('posse reload', /Chat rules are on|No circles are set up/, 20000);
      await sleep(1500);
      return s.since(from);
    };
    check('Posse reloads with no circles', /No circles are set up/.test(await posseReload('circles: []\n')));
    await checkDots('With no circles, Tester is sent all three dots', bots.Tester, count(3));
    await checkDots('and so is another player', bots.Blair, count(3));
    check('Posse reloads with the circles back', /Chat rules are on/.test(await posseReload(DOTS_CONFIG)));
    await checkDots('With circles back, one dot again', bots.Tester, onlyTheEastOne);
    await checkDots('and none for the other circle', bots.Blair, none);

    badMark = s.mark();
    const framesAt = Object.fromEntries(Object.entries(bots).map(([n, b]) => [n, b.frames.length]));
    s.cmd('bmt disableplugin Posse');
    const SHUTS = /Posse was disabled while the server was running/;
    await s.waitLog(new RegExp(`${SHUTS.source}|BMT disableplugin Posse enabled=false`), 20000, badMark);
    if (SHUTS.test(s.since(badMark))) {
      // Posse 0.11.4 and newer (D401): the server goes down and everyone is disconnected before dots could matter.
      const exited = await Promise.race([s.exited.then(() => true), sleep(90000).then(() => false)]);
      check('Posse disabled mid-run: the server shuts itself down', exited);
      check("and every player is disconnected with Posse's message",
        Object.values(bots).every((b) => b.ended !== null && /stopping for a moment/.test(b.kicked || '')),
        JSON.stringify(Object.fromEntries(Object.entries(bots).map(([n, b]) => [n, b.kicked || b.ended]))));
      const most = Object.fromEntries(Object.keys(bots).map((n) => [n, mostDotsSince(bots[n], framesAt[n])]));
      check('and nobody was sent a dot outside their circle on the way out (every bot had a map to read)',
        most.Tester !== null && most.Tester <= 1 && most.Alex !== null && most.Alex <= 1 && most.Blair === 0 && most.Casey === 0,
        JSON.stringify(most));
      skip('Posse disabled mid-run: no dots', 'this Posse stops the server instead; the 0.11.3 run and PlayerDotsTest cover it');
      await stopOrForget();
    } else {
      await checkDots('Posse disabled mid-run: no dots', bots.Tester, none);
      check('and the log warns', OFF_WARNING.test(s.since(badMark)));
      const told = await say(bots.Tester, '/hud show players', /Other players aren't shown on the map right now/);
      check('and /hud show players says why there are none', !!told);
      for (const b of Object.values(bots)) await b.cleanQuit();
      await s.stop();
    }

    section('BlueMapMini without Posse, audience: posse: sharing is off, not unfiltered');
    fs.rmSync(installed, { force: true });
    await s.start(); await sleep(4000);
    bots = await joinAll(['Tester', 'Alex']);
    let m = bots.Alex.chat.length;
    let mark = s.mark();
    const off = await say(bots.Tester, '/hud share everyone', /Sent your coordinates|off on this server|can receive/);
    await sleep(600);
    check('The sender is told sharing is off', /Sharing coordinates is off on this server for now/.test(off || ''), off);
    check('and nobody receives anything', !heard(bots.Alex, m));
    check("The log says Posse isn't installed", /share\.audience follows Posse's player groups, and Posse isn't running/.test(s.since(mark)));
    const noPosseTab = await offersNothing(bots.Tester, '/hud share ');
    check('and Tab offers nobody, though Alex is online', noPosseTab === true, noPosseTab);

    section('BlueMapMini without Posse, players.audience: posse: no dots, not unfiltered');
    await gather(bots);
    await checkDots('Tester is sent a map with no dots', bots.Tester, none);
    check('The log warns that dots are off', OFF_WARNING.test(s.log));
    await reloadWith({ 'players.audience': 'world' });
    await checkDots('Control: with world, Tester is sent the dot', bots.Tester, count(1));
    for (const b of Object.values(bots)) await b.cleanQuit();
    await s.stop();

    section('BlueMapMini without Posse, audience: server: sharing works');
    s.setConfig({ 'share.audience': 'server' });
    await s.start(); await sleep(4000);
    bots = await joinAll(['Tester', 'Alex']);
    m = bots.Alex.chat.length;
    const plain = await say(bots.Tester, '/hud share everyone', /Sent your coordinates|off on this server|can receive/);
    await sleep(600);
    check('A server without chat rules can share', /Sent your coordinates/.test(plain || '') && heard(bots.Alex, m), plain);
    for (const b of Object.values(bots)) await b.cleanQuit();
    await s.stop();

    // A Posse that started paused refuses joins without posse.bypass, so both bots are given it as they log in, on
    // this throwaway server. Its circles check still says no to everyone, bypass included.
    section('Posse paused by a broken config.yml, players.audience: posse: no dots, even with posse.bypass');
    fs.copyFileSync(newJar, installed);
    fs.writeFileSync(s.path('plugins', 'Posse', 'config.yml'), 'circles: [red, blue\n');
    s.setConfig({ 'players.audience': 'posse' });
    await s.start(); await sleep(4000);
    for (const n of ['Tester', 'Alex']) await s.run(`bmt joinperm ${n} posse.bypass`, /BMT joinperm posse\.bypass/, 5000);
    bots = await joinAll(['Tester', 'Alex']);
    await gather(bots);
    await checkDots('Tester is sent a map with no dots', bots.Tester, none);
    await reloadWith({ 'players.audience': 'world' });
    await checkDots('Control: with world, Tester is sent the dot', bots.Tester, count(1));
    for (const b of Object.values(bots)) await b.cleanQuit();
    await s.stop();

    // A Posse from before the circles-only check. Tester and Alex share a circle, so a dot here would mean the
    // missing check was taken for a yes, or chat's check was used instead.
    section('An older Posse without the circles-only check, players.audience: posse: no dots');
    if (!oldJar) {
      skip('An older Posse means no dots', 'set BMM_POSSE_OLD_JAR to a Posse 0.11.0 to 0.11.2 jar');
    } else {
      fs.copyFileSync(oldJar, installed);
      fs.writeFileSync(s.path('plugins', 'Posse', 'config.yml'), DOTS_CONFIG);
      s.setConfig({ 'players.audience': 'posse' });
      await s.start(); await sleep(4000);
      const oldVersion = (s.log.match(/Enabling Posse v(\S+)/) || [])[1];
      check('The older Posse jar is running', !!oldVersion && !/^0\.11\.([3-9]|\d\d)|^0\.(1[2-9])|^[1-9]/.test(oldVersion), oldVersion);
      bots = await joinAll(['Tester', 'Alex']);
      await giveCircles();
      await gather(bots);
      await checkDots('Two players in the same circle are sent no dots', bots.Tester, none);
      await checkDots('either way', bots.Alex, none);
      const lacks = s.log.split('\n').filter((l) => /has no circles-only check\. Update Posse to 0\.11\.3 or newer/.test(l));
      check('The console asks for a Posse update, once', lacks.length === 1, lacks.length);
      check('and names nobody', lacks.every((l) => !/Tester|Alex/.test(l)));
      const told = await say(bots.Tester, '/hud show players', /Other players aren't shown on the map right now/);
      check('and /hud show players says why there are none', !!told);
      await reloadWith({ 'players.audience': 'world' });
      await checkDots('Control: with world, Tester is sent the dot', bots.Tester, count(1));
      for (const b of Object.values(bots)) await b.cleanQuit();
      await s.stop();
    }
  } catch (e) {
    check('posse finished', false, e.stack?.slice(0, 400));
    for (const b of Object.values(bots)) try { await b.cleanQuit(); } catch {}
    try { await stopOrForget(); } catch {}
  }
  fs.rmSync(installed, { force: true });
  summary();
})();
