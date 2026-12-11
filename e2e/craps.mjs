// End-to-end check of craps: the pass line staying until the point is made or a seven comes, odds behind it (up
// to 3-4-5 times), come bets only once there is a point, carried bets that can't be taken back and play out when the
// menu closes, the money over all of it; then the long table with a layout at each end. Same server as slots.mjs.
import { wait, say, check, failures, join, waitLine, amount, balance, SET_MONEY, tallest } from './lib.mjs';

const give = (name, n) => say(SET_MONEY.replace('{player}', name).replace('{amount}', String(n)));
const RESULT = /You get (¥[0-9,]+)|You lose (¥[0-9,]+)|Your bets stay on the table/;
const PASS = 37, COME = 10, FIELD = 13, PLAY = 53;

const a = await join('Shooter');
say('op Shooter');
give('Shooter', 100000);
await wait(1500);

a.lines = [];
a.chat('/casino odds');
check(!!await waitLine(a, /Craps: house edge pass and come 1\.41%.*odds 0%/, 3000), '/casino odds shows craps with odds');

// --- Menu ---
let start = await balance(a), staked = 0, paid = 0;
a.chat('/casino craps');
const win = await new Promise(r => a.once('windowOpen', r));
a.lines = [];
await a.clickWindow(COME, 0, 0);
check(!!await waitLine(a, /Come and don't come open once there is a point/, 3000), 'no come bet on the come-out roll');
a.lines = [];
await a.clickWindow(PASS, 0, 0);
check(!!await waitLine(a, /Pass line/, 3000), 'chip on the pass line');
staked += 10;

const roll = async () => {
  a.lines = [];
  await a.clickWindow(PLAY, 0, 0);
  const l = await waitLine(a, RESULT, 10000);
  const m = l?.match(/You get (¥[0-9,]+)/);
  if (m) paid += amount(m[1]);
  await wait(300);
  return l;
};

// Roll until the point is on (the pass line stays), restarting the line if it is settled on the come-out.
let pointOn = false;
for (let i = 0; i < 30 && !pointOn; i++) {
  const l = await roll();
  if (/stay/.test(l ?? '')) pointOn = true;
  else {
    a.lines = [];
    await a.clickWindow(PASS, 0, 0);
    await waitLine(a, /Pass line/, 3000);
    staked += 10;
  }
}
check(pointOn, 'the point is on');
// Odds: clicks on the pass line now go behind it, up to 3, 4 or 5 times.
let odds = 0, refused = false;
for (let i = 0; i < 6 && !refused; i++) {
  a.lines = [];
  await a.clickWindow(PASS, 0, 0);
  const l = await waitLine(a, /Odds behind the pass line|most odds allowed/, 3000);
  if (/most odds/.test(l ?? '')) refused = true;
  else if (l) { odds++; staked += 10; }
}
check(odds >= 3 && odds <= 5 && refused, `odds taken up to the limit (${odds} chips, then refused)`);
a.lines = [];
await a.clickWindow(COME, 0, 0);
check(!!await waitLine(a, /¥10Come/, 3000), 'come bet once the point is on');
staked += 10;
// Odds can be taken back (they are not a contract bet); right-click on the pass line takes them all.
a.lines = [];
await a.clickWindow(PASS, 1, 0);
const back = await waitLine(a, /Took ¥[0-9,]+.*Odds behind the pass line/, 3000);
check(!!back, `odds taken back: ${back}`);
if (back) staked -= amount(back.match(/¥[0-9,]+/)[0]);

// Play everything out by closing the menu.
a.lines = [];
a.closeWindow(win);
await wait(2500);
for (const l of a.lines) {
  const m = l.match(/You get (¥[0-9,]+)/);
  if (m) paid += amount(m[1]);
  // Bets not yet carried over a roll (this come bet) come back when the menu closes.
  const t = l.match(/Took (¥[0-9,]+)/);
  if (t) staked -= amount(t[1]);
}
await wait(300);
check(await balance(a) === start - staked + paid, `money over pass, odds and come adds up (staked ${staked}, paid ${paid})`);

// --- Table ---
say('tp Shooter -80.5 -60 3.5 180 0');
await wait(1200);
await a.look(Math.PI, -0.75, true);
await wait(500);
a.lines = [];
a.chat('/casino place craps');
check(!!await waitLine(a, /Placed a craps table/), 'craps table placed');
await wait(1500);
const parts = Object.values(a.entities).filter(e => e.name === 'interaction' && e.position.distanceTo(a.entity.position) < 7);
const main = tallest(parts);
check(parts.length > 60, `long table has cells at both ends (${parts.length})`);
// Find a pass line cell at each end: try cells nearest first, taking each wrong chip back.
const cells = parts.filter(e => e !== main).sort((p, q) => p.position.distanceTo(a.entity.position) - q.position.distanceTo(a.entity.position));
const passCells = [];
for (const c of cells) {
  if (passCells.length === 2 || passCells.length && c.position.distanceTo(passCells[0].position) < 1.7) continue;
  a.lines = [];
  a.activateEntity(c);
  const l = await waitLine(a, /Your bets: ¥/, 2000);
  if (/Pass line/.test(l ?? '') && !/Don't/.test(l)) passCells.push(c);
  a.attack(c);
  await wait(200);
}
check(passCells.length === 2 && passCells[0].position.distanceTo(passCells[1].position) > 1.7, `a pass line at each end (${passCells.length})`);
start = await balance(a);
a.lines = [];
a.activateEntity(passCells[0]);
await waitLine(a, /Your bets: ¥10/, 3000);
a.activateEntity(main);
const l = await waitLine(a, RESULT, 20000);
check(!!l, `table roll: ${l}`);
if (l && /stay/.test(l)) {
  await wait(5000); // the result stays on show for a moment; then the layout opens again
  a.lines = [];
  a.attack(passCells[0]);
  check(!!await waitLine(a, /stays until it wins or loses/, 3000), 'table: the pass line stays');
  // A reload rebuilds the table but keeps a pass line on a point: no refund, no instant roll.
  const held = await balance(a);
  a.lines = [];
  a.chat('/casino reload');
  await waitLine(a, /Reloaded/, 5000);
  await wait(1500);
  check(!a.lines.some(x => /Took ¥|You lose|You get/.test(x)) && await balance(a) === held, 'reload keeps the pass line on the point');
}
await wait(6000);
await a.lookAt(main.position.offset(0, 0.1, 0), true);
await wait(300);
a.lines = [];
const kept = l && /stay/.test(l);
const after = [];
const note = m => after.push(m.toString());
a.on('message', note);
a.chat('/casino remove');
check(!!await waitLine(a, /Removed/), 'craps table removed');
a.off('message', note);
// Removed for good: a pass line on a point is rolled out to the end (the result comes before "Removed"), not handed back.
if (kept) check(after.some(x => /You lose|You get/.test(x)) && !after.some(x => /Took ¥10 back/.test(x)), `removing rolls the pass line out (${after.join(' | ')})`);

console.log(failures() ? `${failures()} FAILED` : 'all passed');
a.quit();
process.exit(failures() ? 1 : 0);
