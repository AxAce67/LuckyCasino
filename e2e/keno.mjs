// End-to-end check of keno: 80 numbers on two pages, marking numbers, the card limit, quick pick, a draw paid by
// the pay table, closing mid-draw, and a keno machine in the world whose screen shows the draw. Same server as slots.mjs.
import { wait, say, check, failures, join, waitLine, amount, balance, SET_MONEY, boxWidth, boxHeight, net } from './lib.mjs';

const give = (name, n) => say(SET_MONEY.replace('{player}', name).replace('{amount}', String(n)));
const RESULT = /^(?:Win \+¥[0-9,]+|Loss -¥[0-9,]+|Push) \| (\d+) of (\d+) hit/;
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
  const hits = Number(m[1]), paid = net(l) + 10; // what came back on the ¥10 bet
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
  check(await balance(a) === start + net(l), 'money after closing');
}

// A keno lounge in the world: the board, the desk with its buttons, the blower.
say('tp Keno -140.5 -60 3.5 180 0');
await wait(1200);
await a.look(Math.PI, -0.75, true);
await wait(500);
a.lines = [];
a.chat('/casino place keno');
check(!!await waitLine(a, /Placed a keno lounge/), 'keno lounge placed');
await wait(1500);
const near = Object.values(a.entities).filter(e => e.position.distanceTo(a.entity.position) < 7);
const boxes = near.filter(e => e.name === 'interaction');
const cellBoxes = boxes.filter(e => Math.abs(boxHeight(e) - 0.27) < 0.01);
const buttonBoxes = boxes.filter(e => Math.abs(boxHeight(e) - 0.14) < 0.01);
check(cellBoxes.length === 80, `the board has 80 numbers to click (${cellBoxes.length})`);
check(buttonBoxes.length === 4, `the desk has 4 buttons (${buttonBoxes.length})`);
check(near.filter(e => e.name === 'text_display').length >= 80, 'the numbers are shown on the board');
const drawButton = buttonBoxes.reduce((m, e) => (m && boxWidth(m) >= boxWidth(e) ? m : e), null);
// Clear whatever the menu left marked, then mark three numbers on the board.
a.lines = [];
for (const c of cellBoxes.slice(0, 3)) {
  a.activateEntity(c);
  await wait(250);
}
const boardMarked = a.lines.filter(l => /Marked \d+/.test(l)).pop();
check(!!boardMarked, `marking on the board: ${boardMarked}`);
const markedCount = Number(boardMarked?.match(/Marked (\d+)/)?.[1] ?? 0);
start = await balance(a);
a.lines = [];
a.activateEntity(drawButton);
const res = await waitLine(a, RESULT, 15000);
check(!!res, `draw at the lounge: ${res}`);
if (res) {
  const m = res.match(RESULT);
  check(Number(m[2]) === markedCount, `the draw used the board's ${markedCount} marks`);
  await wait(300);
  check(await balance(a) === start + net(res), `the money follows the result (${net(res)})`);
}
// (Sneak + DRAW opens the menu; mineflayer does not send the 1.21.6+ sneak input, so it isn't checked here.)
await a.lookAt(drawButton.position.offset(0, 0.05, 0), true);
await wait(300);
a.lines = [];
a.chat('/casino remove');
check(!!await waitLine(a, /Removed/), 'keno lounge removed');

console.log(failures() ? `${failures()} FAILED` : 'all passed');
a.quit();
process.exit(failures() ? 1 : 0);
