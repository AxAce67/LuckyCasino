// End-to-end check of keno: 80 numbers on two pages, marking numbers, the card limit, quick pick, a draw paid by
// the pay table, closing mid-draw, and a keno machine in the world whose screen shows the draw. Same server as slots.mjs.
import { wait, say, check, failures, join, waitLine, amount, balance, SET_MONEY } from './lib.mjs';

const give = (name, n) => say(SET_MONEY.replace('{player}', name).replace('{amount}', String(n)));
const RESULT = /(\d+) of (\d+) hit(?:! You get (¥[0-9,]+)|\. You lose)/;
const slot = n => Math.floor(((n - 1) % 40) / 8) * 9 + (n - 1) % 8;
const QUICK = 45, CLEAR = 46, PLAY = 53, PAYS = 52, PAGE = 17;
// Pays for 3 picks, in tenths of the bet: 2 hits 2x, 3 hits 45x.
const PAY3 = { 2: 20, 3: 450 };

const a = await join('Keno');
say('op Keno');
give('Keno', 100000);
await wait(1500);

a.lines = [];
a.chat('/casino odds');
check(!!await waitLine(a, /Keno: 20 of 80 numbers are drawn/, 3000), '/casino odds shows keno');

a.chat('/casino keno');
const win = await new Promise(r => a.once('windowOpen', r));
check(win.slots[slot(40)]?.count === 40 && win.slots[slot(1)]?.name === 'paper', 'numbers 1 to 40 on the first page');
await a.clickWindow(PAGE, 0, 0);
await wait(300);
check(win.slots[slot(80)]?.count === 80 && win.slots[slot(41)]?.count === 41, `numbers 41 to 80 on the second (${win.slots[slot(80)]?.count})`);
await a.clickWindow(slot(77), 0, 0);
await a.clickWindow(PAGE, 0, 0);
await wait(300);
for (const n of [3, 17]) await a.clickWindow(slot(n), 0, 0);
await wait(300);
check(win.slots[slot(17)]?.name === 'lime_concrete', 'marked number turns green');
check(JSON.stringify(win.slots[PAYS]?.customName ?? '').includes('3 picks'), 'pay table for 3 picks');

// Play a few rounds and check the money each time.
for (let round = 0; round < 3; round++) {
  const start = await balance(a);
  a.lines = [];
  await a.clickWindow(PLAY, 0, 0);
  const l = await waitLine(a, RESULT, 8000);
  check(!!l, `draw ${round + 1}: ${l}`);
  if (!l) continue;
  const m = l.match(RESULT);
  const hits = Number(m[1]), paid = m[3] ? amount(m[3]) : 0;
  check(Number(m[2]) === 3, 'three picks counted');
  check(paid === Math.floor(10 * (PAY3[hits] ?? 0) / 10), `pays the table for ${hits} hits (${paid})`);
  await wait(300);
  check(await balance(a) === start - 10 + paid, 'money adds up');
  const golds = [3, 17].filter(n => win.slots[slot(n)]?.name === 'gold_block').length;
  check(golds <= hits, `hits on this page light up gold (${golds} of ${hits})`);
}

// The card holds ten.
await a.clickWindow(CLEAR, 0, 0);
for (let n = 1; n <= 10; n++) await a.clickWindow(slot(n), 0, 0);
a.lines = [];
await a.clickWindow(slot(11), 0, 0);
check(!!await waitLine(a, /up to 10 numbers/, 3000), 'eleventh mark refused');

// Quick pick keeps the count; right-click adds one.
await a.clickWindow(CLEAR, 0, 0);
await a.clickWindow(QUICK, 0, 0);
await wait(300);
const markedHere = () => Array.from({ length: 40 }, (_, i) => win.slots[slot(i + 1)]?.name).filter(x => x === 'lime_concrete').length;
const marked = async () => {
  const one = markedHere();
  await a.clickWindow(PAGE, 0, 0);
  await wait(300);
  const two = markedHere();
  await a.clickWindow(PAGE, 0, 0);
  await wait(300);
  return one + two;
};
const q5 = await marked();
check(q5 === 5, `quick pick on an empty card marks 5 (${q5})`);
await a.clickWindow(QUICK, 1, 0);
await wait(300);
const q6 = await marked();
check(q6 === 6, `right-click quick pick marks 6 (${q6})`);

// Close mid-draw: settles at once.
let start = await balance(a);
a.lines = [];
await a.clickWindow(PLAY, 0, 0);
await wait(150);
a.closeWindow(win);
const l = await waitLine(a, RESULT, 3000);
check(!!l, `closing mid-draw settles: ${l}`);
if (l) {
  const m = l.match(RESULT);
  await wait(300);
  check(await balance(a) === start - 10 + (m[3] ? amount(m[3]) : 0), 'money after closing');
}

// A keno board in the world.
say('tp Keno -140.5 -60 3.5 180 0');
await wait(1200);
await a.look(Math.PI, -0.75, true);
await wait(500);
a.lines = [];
a.chat('/casino place keno');
check(!!await waitLine(a, /Placed a keno machine/), 'keno machine placed');
await wait(1500);
const screen = Object.values(a.entities).filter(e => e.name === 'text_display' && e.position.distanceTo(a.entity.position) < 5);
check(screen.length >= 80, `machine screen has the 80 numbers (${screen.length})`);
const boxes = Object.values(a.entities).filter(e => e.name === 'interaction' && e.position.distanceTo(a.entity.position) < 5);
const hit = boxes[0];
const opened = new Promise(r => a.once('windowOpen', r));
a.activateEntity(hit);
const w2 = await Promise.race([opened, wait(3000).then(() => null)]);
check(!!w2, 'clicking the machine opens keno');
if (w2) {
  // A draw from the machine: the result comes as in the menu.
  a.lines = [];
  await a.clickWindow(PLAY, 0, 0);
  check(!!await waitLine(a, RESULT, 8000), 'draw played from the machine');
  a.closeWindow(w2);
}
await a.lookAt(hit.position.offset(0, 0.5, 0), true);
await wait(300);
a.lines = [];
a.chat('/casino remove');
check(!!await waitLine(a, /Removed/), 'keno machine removed');

console.log(failures() ? `${failures()} FAILED` : 'all passed');
a.quit();
process.exit(failures() ? 1 : 0);
