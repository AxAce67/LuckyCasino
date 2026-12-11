// End-to-end check of craps: the pass line in the menu staying until the point is made or a seven comes, the line
// closed while the point is on, carried bets that can't be taken back and play out when the menu closes, and a
// table in the world. Same server as slots.mjs.
import { wait, say, check, failures, join, waitLine, amount, balance, SET_MONEY } from './lib.mjs';

const give = (name, n) => say(SET_MONEY.replace('{player}', name).replace('{amount}', String(n)));
const RESULT = /You get (¥[0-9,]+)|You lose (¥[0-9,]+)|Your bets stay on the table/;
const PASS = 1, FIELD = 4, PLAY = 53;

const a = await join('Shooter');
say('op Shooter');
give('Shooter', 100000);
await wait(1500);

a.lines = [];
a.chat('/casino odds');
check(!!await waitLine(a, /Craps: house edge pass line 1\.41%/, 3000), '/casino odds shows craps');

// --- Menu: a pass line bet until it is settled ---
let start = await balance(a);
a.chat('/casino craps');
let win = await new Promise(r => a.once('windowOpen', r));
a.lines = [];
await a.clickWindow(PASS, 0, 0);
check(!!await waitLine(a, /Pass line\s*Your bets: ¥10|¥10.*Pass line/, 3000), 'chip on the pass line');
let paid = null, rolls = 0, sawPoint = false;
while (paid === null && rolls < 40) {
  a.lines = [];
  await a.clickWindow(PLAY, 0, 0);
  const l = await waitLine(a, RESULT, 10000);
  rolls++;
  if (!l) break;
  if (/stay/.test(l)) {
    if (!sawPoint) {
      sawPoint = true;
      await wait(300);
      a.lines = [];
      await a.clickWindow(PASS, 0, 0);
      check(!!await waitLine(a, /The point is on/, 3000), 'pass line closed while the point is on');
      await a.clickWindow(PASS, 1, 0);
      check(!!await waitLine(a, /stays until it wins or loses/, 3000), 'a carried bet can\'t be taken back');
    }
    await wait(300);
    continue;
  }
  const m = l.match(RESULT);
  paid = m[1] ? amount(m[1]) : 0;
}
check(paid !== null, `pass line settled after ${rolls} rolls (paid ${paid})`);
check(paid === 0 || paid === 20, 'pass pays even money');
await wait(300);
check(await balance(a) === start - 10 + paid, 'menu money adds up');

// Close the menu with the point on: the pass line plays out.
let tries = 0, carried = false;
while (!carried && tries++ < 10) {
  start = await balance(a);
  a.lines = [];
  await a.clickWindow(PASS, 0, 0);
  await waitLine(a, /Your bets: ¥10/, 3000);
  a.lines = [];
  await a.clickWindow(PLAY, 0, 0);
  const l = await waitLine(a, RESULT, 10000);
  if (l && /stay/.test(l)) carried = true;
  else await wait(300);
}
check(carried, 'got a pass line carried over a roll');
a.lines = [];
a.closeWindow(win);
const out = await waitLine(a, /You get (¥[0-9,]+)|You lose (¥[0-9,]+)/, 5000);
check(!!out, `closing the menu plays the bet out: ${out}`);
if (carried && out) {
  const m = out.match(/You get (¥[0-9,]+)|You lose (¥[0-9,]+)/);
  await wait(300);
  check(await balance(a) === start - 10 + (m[1] ? amount(m[1]) : 0), 'money after playing out');
}

// --- Table: a field bet, ready, one roll ---
say('tp Shooter -80.5 -60 3.5 180 0');
await wait(1200);
await a.look(Math.PI, -0.75, true);
await wait(500);
a.lines = [];
a.chat('/casino place craps');
check(!!await waitLine(a, /Placed a craps table/), 'craps table placed');
await wait(1500);
const parts = Object.values(a.entities).filter(e => e.name === 'interaction' && e.position.distanceTo(a.entity.position) < 5);
const main = parts.reduce((m, e) => (m && m.height >= e.height ? m : e), null);
check(parts.length > 30, `table has its cells (${parts.length})`);
// The nearest cell is the pass line.
const cells = parts.filter(e => e !== main).sort((p, q) => p.position.distanceTo(a.entity.position) - q.position.distanceTo(a.entity.position));
start = await balance(a);
a.lines = [];
a.activateEntity(cells[0]);
const placed = await waitLine(a, /Your bets: ¥/, 3000);
check(/Pass line/.test(placed ?? ''), `chip on the table's pass line: ${placed}`);
a.activateEntity(main);
const l = await waitLine(a, RESULT, 20000);
check(!!l, `table roll: ${l}`);
if (l && /stay/.test(l)) {
  a.lines = [];
  a.attack(cells[0]);
  check(!!await waitLine(a, /stays until it wins or loses/, 3000), 'table: carried bet stays');
}
await wait(6000);
await a.lookAt(main.position.offset(0, 0.1, 0), true);
await wait(300);
a.lines = [];
a.chat('/casino remove');
check(!!await waitLine(a, /Removed/), 'craps table removed');

console.log(failures() ? `${failures()} FAILED` : 'all passed');
a.quit();
process.exit(failures() ? 1 : 0);
