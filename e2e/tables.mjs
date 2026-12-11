// End-to-end check of baccarat, sic bo, big six and casino hold'em: the odds, the menus, and a table of
// each in the world (a chip on the layout, ready, the round, the payout; hold'em's call, fold and walking
// away). Same server as slots.mjs.
import { wait, say, check, failures, join, waitLine, amount, balance, SET_MONEY, tallest } from './lib.mjs';

const give = (name, n) => say(SET_MONEY.replace('{player}', name).replace('{amount}', String(n)));
const near = (b, at, r = 4) => Object.values(b.entities).filter(e => e.name === 'interaction' && e.position.distanceTo(at) < r);

const a = await join('Croupier');
const c = await join('Kibitzer');
say('op Croupier');
say('difficulty peaceful');
give('Croupier', 100000);
give('Kibitzer', 100000);
await wait(1500);

// --- Odds ---
a.lines = [];
a.chat('/casino odds');
for (const [game, re] of [['baccarat', /Baccarat: 8 decks/], ['sic bo', /Sic bo: Macau pays/], ['big six', /Big six: 54 segments/],
  ['hold\'em', /Casino hold'em: the ante pays/]]) {
  check(!!await waitLine(a, re, 3000), `/casino odds shows ${game}`);
}

// --- Menus open ---
for (const game of ['baccarat', 'sicbo', 'bigsix']) {
  a.chat('/casino ' + game);
  const win = await Promise.race([new Promise(r => a.once('windowOpen', r)), wait(3000).then(() => null)]);
  check(!!win && win.slots.length >= 54, `${game} menu opened`);
  if (win) a.closeWindow(win);
  await wait(300);
}

// Hold'em in the menu: deal, call, settle; the money adds up.
{
  const before = await balance(a);
  a.chat('/casino holdem');
  const win = await new Promise(r => a.once('windowOpen', r));
  check(win.slots.length >= 54, 'hold\'em menu opened');
  a.lines = [];
  await a.clickWindow(53, 0, 0);   // deal
  await wait(5000);                // seven cards, 8 ticks apart
  await a.clickWindow(53, 0, 0);   // call
  const l = await waitLine(a, /You get ¥[0-9,]+|You lose ¥[0-9,]+|comes back/, 8000);
  check(!!l, `menu hand settled: ${l}`);
  a.closeWindow(win);
  if (l) {
    const back = /You lose/.test(l) ? 0 : amount(l.match(/¥[0-9,]+/)[0]);
    check(await balance(a) === before - 30 + back, `menu money adds up (back ${back})`);
  }
}

// --- One-outcome tables ---
const RESULT = /You get (¥[0-9,]+)|You lose (¥[0-9,]+)/;
let x = 60; // clear of tables kept around x -30..30 for people to try
for (const game of ['baccarat', 'sicbo', 'bigsix']) {
  x += 12;
  say(`tp Croupier ${x + 0.5} -60 3.5 180 0`);
  await wait(1200);
  await a.look(Math.PI, -0.75, true);
  await wait(500);
  a.lines = [];
  a.chat('/casino place ' + game);
  check(!!await waitLine(a, /Placed a /), `${game} placed`);
  await wait(1500);
  const parts = near(a, a.entity.position, 5);
  const main = tallest(parts);
  const cells = parts.filter(e => e !== main).sort((p, q) => p.position.distanceTo(a.entity.position) - q.position.distanceTo(a.entity.position));
  check(!!main && cells.length > 4, `${game}: main part and ${cells.length} cells`);
  if (!main || !cells.length) continue;

  const before = await balance(a);
  a.lines = [];
  a.activateEntity(cells[0]);
  const placed = await waitLine(a, /Your bets: ¥/, 3000);
  check(!!placed, `${game}: chip placed: ${placed}`);
  const staked = placed ? amount(placed.match(/Your bets: (¥[0-9,]+)/)[1]) : 0;
  // Taken back with a left-click, then down again.
  a.attack(cells[0]);
  check(!!await waitLine(a, /Took ¥/, 3000), `${game}: left-click takes the chip back`);
  a.activateEntity(cells[0]);
  await waitLine(a, /Your bets: ¥/, 3000);
  // Alone at the table: ready on the main part starts the round now.
  a.activateEntity(main);
  const l = await waitLine(a, RESULT, 20000);
  check(!!l, `${game}: round settled: ${l}`);
  if (l) {
    const [, got] = l.match(RESULT);
    const paid = got ? amount(got) : 0;
    check(await balance(a) === before - staked + paid, `${game}: money adds up (bet ${staked}, back ${paid})`);
  }

  // Walking away with a chip down gives it back.
  await wait(5500);
  const mid = await balance(a);
  a.lines = [];
  a.activateEntity(cells[0]);
  await waitLine(a, /Your bets: ¥/, 3000);
  say(`tp Croupier ${x + 0.5} -60 12.5 180 0`);
  check(!!await waitLine(a, /You left the table; your bets were taken back/, 4000), `${game}: walking away refunds`);
  check(await balance(a) === mid, `${game}: money back after walking away`);
  say(`tp Croupier ${x + 0.5} -60 3.5 180 0`);
  await wait(1200);
  await a.lookAt(main.position.offset(0, 0.1, 0), true);
  a.lines = [];
  await wait(300);
  a.chat('/casino remove');
  check(!!await waitLine(a, /Removed/), `${game}: removed`);
}

// --- Hold'em table ---
{
  x += 12;
  say(`tp Croupier ${x + 0.5} -60 3.5 180 0`);
  say(`tp Kibitzer ${x + 2.5} -60 3.5 180 0`);
  await wait(1200);
  await a.look(Math.PI, -0.75, true);
  await wait(500);
  a.lines = [];
  a.chat('/casino place holdem');
  check(!!await waitLine(a, /Placed a casino hold'em table/), 'hold\'em placed');
  await wait(1500);
  // ANTE is on the player's left, CALL on the right. Mineflayer's yaw 0 looks towards -z.
  const yaw = a.entity.yaw, right = { x: Math.cos(yaw), z: -Math.sin(yaw) };
  const side = e => (e.position.x - a.entity.position.x) * right.x + (e.position.z - a.entity.position.z) * right.z;
  const boxes = near(a, a.entity.position, 5).sort((p, q) => side(p) - side(q));
  check(boxes.length === 3, `ante, call and deal boxes (${boxes.length})`);
  // DEAL sits to the right of CALL, towards the dealer.
  const [ante, call, deal] = boxes;

  // Chips on the ante, one taken back with a left-click, then DEAL.
  let before = await balance(a);
  a.lines = [];
  a.activateEntity(call);
  check(!!await waitLine(a, /Right-click ANTE to put chips down/, 3000), 'CALL before any ante says how to start');
  a.activateEntity(ante);
  check(!!await waitLine(a, /Ante down/, 3000), 'a chip on the ante');
  a.activateEntity(ante);
  await wait(400);
  check(await balance(a) === before - 20, 'two chips: ante ¥20');
  a.attack(ante);
  check(!!await waitLine(a, /Took your ante back: ¥20/, 3000), 'left-click takes the ante back');
  check(await balance(a) === before, 'ante money back');

  // Call: ante 10, call 20.
  a.lines = [];
  a.activateEntity(ante);
  await waitLine(a, /Ante down/, 3000);
  a.activateEntity(deal);
  check(!!await waitLine(a, /You have .*Right-click CALL/, 6000), 'dealt; asked to call or fold');
  c.lines = [];
  c.activateEntity(c.entities[ante.id]);
  check(!!await waitLine(c, /Someone is playing a hand here/, 3000), 'a second player waits');
  a.activateEntity(call);
  let l = await waitLine(a, /You get ¥[0-9,]+|You lose ¥[0-9,]+|comes back/, 8000);
  check(!!l, `called hand settled: ${l}`);
  if (l) {
    const back = /You lose/.test(l) ? 0 : amount(l.match(/¥[0-9,]+/)[0]);
    check(await balance(a) === before - 30 + back, `table call money adds up (back ${back})`);
  }

  // Fold: the ante is lost.
  before = await balance(a);
  a.lines = [];
  a.activateEntity(ante);
  await waitLine(a, /Ante down/, 3000);
  a.activateEntity(deal);
  check(!!await waitLine(a, /You have /, 6000), 'dealt again');
  a.activateEntity(ante);
  check(!!await waitLine(a, /You folded and lost ¥10/, 6000), 'fold loses the ante');
  check(await balance(a) === before - 10, 'fold money');

  // Walk away while deciding: a fold.
  before = await balance(a);
  a.lines = [];
  a.activateEntity(ante);
  await waitLine(a, /Ante down/, 3000);
  a.activateEntity(deal);
  check(!!await waitLine(a, /You have /, 6000), 'dealt a third time');
  say(`tp Croupier ${x + 0.5} -60 12.5 180 0`);
  check(!!await waitLine(a, /You left the table: you fold/, 4000), 'walking away folds');
  await wait(2000);
  check(await balance(a) === before - 10, 'walking away loses the ante');
  say(`tp Croupier ${x + 0.5} -60 3.5 180 0`);
  await wait(1200);
  await a.lookAt(ante.position.offset(0, 0.04, 0), true);
  a.lines = [];
  await wait(300);
  a.chat('/casino remove');
  check(!!await waitLine(a, /Removed/), 'hold\'em removed');
}

console.log(failures() ? `${failures()} FAILED` : 'all passed');
a.quit();
c.quit();
process.exit(failures() ? 1 : 0);
