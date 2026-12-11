// End-to-end check of roulette: the board as a menu (bets on and off, a spin, the payout) and a table in
// the world (a chip on the layout, the countdown, the spin, the payout). Same server as slots.mjs.
import { wait, say, check, failures, join, waitLine, amount, balance, SET_MONEY, tallest, boxWidth } from './lib.mjs';

const RESULT = /The ball lands on (\d+)\. (?:Paid (¥[0-9,]+)|Lost (¥[0-9,]+))/;
const give = (name, n) => say(SET_MONEY.replace('{player}', name).replace('{amount}', String(n)));

const a = await join('Wheelie');
say('difficulty peaceful');
give('Wheelie', 10000);
await wait(1500);

a.lines = [];
a.chat('/casino odds');
check(!!await waitLine(a, /Roulette: one zero, every bet keeps 2\.7/, 4000), '/casino odds shows the roulette edge');

// --- Menu ---
let money = await balance(a);
check(money === 10000, `starting money ${money}`);
a.chat('/casino roulette');
let win = await new Promise(r => a.once('windowOpen', r));
check(win.slots.length >= 54, 'board opened');
check(win.slots[16]?.count === 17, 'number 17 is a stack of 17');

await a.clickWindow(16, 0, 0);   // 10 on 17
await a.clickWindow(39, 0, 0);   // 10 on red
await a.clickWindow(39, 0, 0);   // 10 more on red
await wait(400);
check(await balance(a) === 9970, 'three chips taken');
await a.clickWindow(16, 1, 0);   // right-click: 17 back
await wait(400);
check(await balance(a) === 9980, 'right-click gives the chip back');

a.lines = [];
await a.clickWindow(53, 0, 0);   // spin
let l = await waitLine(a, RESULT, 15000);
check(!!l, `menu spin finished: ${l}`);
if (l) {
  const [, n, paid] = l.match(RESULT);
  const red = [1,3,5,7,9,12,14,16,18,19,21,23,25,27,30,32,34,36].includes(Number(n));
  check(paid ? red && amount(paid) === 40 : !red, `red bet of 20 paid right on ${n}`);
  check(await balance(a) === 9980 + (paid ? 40 : 0), 'balance after the spin');
}

// Closing the board with chips down gives them back.
a.chat('/casino roulette');
win = await new Promise(r => a.once('windowOpen', r));
money = await balance(a);
await a.clickWindow(0, 0, 0);
await wait(300);
a.closeWindow(win);
check(await balance(a) === money, 'closing the board returns the chips');

// --- Table ---
// Its own table, away from tables kept around z 5 for people to try.
say('op Wheelie');
say('tp Wheelie -6.5 -60 -36.5 180 0');
await wait(1500);
await a.look(Math.PI, -0.75, true);
await wait(400);
a.lines = [];
a.chat('/casino place roulette');
check(!!await waitLine(a, /Placed a roulette table/, 3000), 'roulette table placed');
await wait(1500);
const cells = Object.values(a.entities).filter(e => e.name === 'interaction' && e.position.distanceTo(a.entity.position) < 4);
check(cells.length > 40, `table has clickable spots (${cells.length})`);
money = await balance(a);
// The spots on the layout are small; the biggest one is the wheel.
const spot = cells.filter(e => boxWidth(e) < 0.5).sort((x, y) => x.position.distanceTo(a.entity.position) - y.position.distanceTo(a.entity.position))[0];
a.lines = [];
a.activateEntity(spot);
const placed = await waitLine(a, /^Bet.*On the table/, 3000);
check(!!placed, `chip placed on the table: ${placed}`);
const bet = placed ? amount(placed.match(/¥[0-9,]+/)[0]) : 0;
// Ready: alone at the table, right-clicking the wheel spins it at once.
const wheel = tallest(cells);
const asked = Date.now();
a.activateEntity(wheel);
l = await waitLine(a, RESULT, 45000);
check(!!l, `table spin finished: ${l}`);
check(Date.now() - asked < 15000, `spun without waiting for the countdown (${Math.round((Date.now() - asked) / 1000)}s)`);
if (l) {
  const [, , paid] = l.match(RESULT);
  check(await balance(a) === money - bet + (paid ? amount(paid) : 0), 'balance after the table spin');
}

await wait(4000);
await a.lookAt(wheel.position.offset(0, 0.1, 0), true);
await wait(300);
a.lines = [];
a.chat('/casino remove');
check(!!await waitLine(a, /Removed/, 3000), 'roulette table removed');

a.quit();
console.log(failures() ? `${failures()} failed` : 'all passed');
process.exit(failures() ? 1 : 0);
