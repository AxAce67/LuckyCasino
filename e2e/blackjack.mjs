// End-to-end check of blackjack: the menu (hit, stand, double, closing mid-round) and a table in the
// world with two players, a taken seat, and leaving a seat before the round. Same server as slots.mjs.
import { wait, say, check, failures, join, waitLine, amount, balance, SET_MONEY } from './lib.mjs';

const RESULT = /Win: \+|Blackjack! \+|Push: |Lose: -|Bust: -/;
const net = line => {
  const n = amount(line.match(/[+-]?¥[0-9,]+/)?.[0] ?? '0');
  return /Win:|Blackjack!/.test(line) ? n : /Push:/.test(line) ? 0 : -n;
};
/** Waits for a round's results (one line per hand) and returns the money won or lost. */
const results = async (b, ms = 15000) => {
  const first = await waitLine(b, RESULT, ms);
  if (!first) return null;
  await wait(400);
  let total = net(first);
  for (const l of b.lines.splice(0).filter(l => RESULT.test(l))) total += net(l);
  return total;
};
const give = (name, n) => say(SET_MONEY.replace('{player}', name).replace('{amount}', String(n)));

const a = await join('CardShark');
const c = await join('Punter');
say('difficulty peaceful');
say('op CardShark');
give('CardShark', 10000);
give('Punter', 10000);
await wait(1500);

a.lines = [];
a.chat('/casino odds');
await wait(500);
a.chat('/casino odds'); // the edge is measured in the background on start
check(!!await waitLine(a, /Blackjack: 6 decks, dealer stands on soft 17, blackjack pays 3:2\. House edge with perfect play: 0\.[2-6][0-9]*%/, 4000),
  '/casino odds shows the blackjack rules and an edge near 0.4%');

// --- Menu ---
let money = await balance(a);
check(money === 10000, `starting money ${money}`);
a.chat('/casino blackjack');
const win = await new Promise(r => a.once('windowOpen', r));
check(win.slots.length >= 54, 'menu opened');
let expected = money, rounds = 0, doubled = false, hit = false;
for (let i = 0; i < 8; i++) {
  a.lines = [];
  await a.clickWindow(53, 0, 0); // deal
  let done = null;
  for (let step = 0; step < 12 && done === null; step++) {
    const l = await waitLine(a, /Your move:|Win: \+|Blackjack! \+|Push: |Lose: -|Bust: -/, 8000);
    if (!l) break;
    if (/Your move:/.test(l)) {
      await wait(200);
      if (!doubled && /\[Double\]/.test(l)) { doubled = true; await a.clickWindow(52, 0, 0); }
      else if (!hit) { hit = true; await a.clickWindow(50, 0, 0); }
      else await a.clickWindow(51, 0, 0);
    } else {
      a.lines.unshift(l);
      done = await results(a, 1000);
    }
  }
  if (done === null) { check(false, `menu round ${i} finished`); break; }
  expected += done;
  rounds++;
  await wait(500);
}
check(rounds === 8, `played ${rounds} menu rounds (doubled: ${doubled}, hit: ${hit})`);
// Close mid-round: every hand stands and the round is paid at once.
a.lines = [];
await a.clickWindow(53, 0, 0);
await wait(200);
a.closeWindow(win);
const closed = await results(a, 3000);
check(closed !== null, 'closing mid-round settles at once');
expected += closed ?? 0;
money = await balance(a);
check(money === expected, `menu money adds up: expected ${expected}, have ${money}`);

// --- Table ---
say('tp CardShark 10.5 -60 -35.5 180 0');
say('tp Punter 11.5 -60 -35.5 180 0');
await wait(1200);
await a.look(Math.PI, -0.75, true);
await wait(500);
a.lines = [];
a.chat('/casino place blackjack');
check(!!await waitLine(a, /Placed a blackjack table/), 'table placed');
await wait(1200);
const center = a.entity.position;
const boxes = Object.values(a.entities).filter(e => e.name === 'interaction' && e.position.distanceTo(center) < 5);
// The shoe's click box stands higher than the betting circles'.
const shoe = boxes.reduce((m, e) => (m == null || e.position.y > m.position.y ? e : m), null);
const seats = boxes.filter(e => e !== shoe).sort((p, q) => p.position.x - q.position.x);
check(seats.length === 3 && !!shoe, `three seats and the shoe (${seats.length})`);
const moneyA = await balance(a), moneyB = await balance(c);
a.lines = []; c.lines = [];
a.activateEntity(seats[0]);
check(!!await waitLine(a, /You sit with ¥10/), 'first player sits');
c.activateEntity(c.entities[seats[0].id]);
check(!!await waitLine(c, /That seat is taken/), 'a taken seat is refused');
c.activateEntity(c.entities[seats[2].id]);
check(!!await waitLine(c, /You sit with ¥10/), 'second player sits');
// Right-click your circle again: another chip.
a.lines = [];
a.activateEntity(seats[0]);
check(!!await waitLine(a, /Bet ¥20/, 3000), 'another chip: ¥20 on the circle');
// The shoe: ready; the round starts once both are.
a.activateEntity(shoe);
c.activateEntity(c.entities[shoe.id]);
// Both ready: the round starts at once. A stands by the chat button's command, B by left-clicking its seat.
let netA = null, netB = null;
const play = async (b, seat, byCommand) => {
  for (let step = 0; step < 12; step++) {
    const l = await waitLine(b, /Your move:|Win: \+|Blackjack! \+|Push: |Lose: -|Bust: -/, 30000);
    if (!l) return null;
    if (/Your move:/.test(l)) {
      await wait(300);
      if (byCommand) b.chat('/casino bj stand'); else b.attack(seat);
    } else {
      b.lines.unshift(l);
      return results(b, 1000);
    }
  }
  return null;
};
[netA, netB] = await Promise.all([play(a, seats[0], true), play(c, c.entities[seats[2].id], false)]);
check(netA !== null && netB !== null, `both players got results (${netA}, ${netB})`);
await wait(500);
check(await balance(a) === moneyA + (netA ?? 0), 'first player money adds up');
check(await balance(c) === moneyB + (netB ?? 0), 'second player money adds up');

// Leave before the round: the bet comes back.
await wait(5500); // results stay on the table for five seconds
const before = await balance(a);
a.lines = [];
a.activateEntity(seats[0]);
check(!!await waitLine(a, /You sit with/), 'sits again');
a.attack(seats[0]);
check(!!await waitLine(a, /You left the table\. ¥10 was returned/), 'leaving returns the bet');
await wait(300);
check(await balance(a) === before, 'money back after leaving');

await a.lookAt(seats[1].position.offset(0, 0.06, 0), true); // the betting circle
a.lines = [];
await wait(300); // let the look reach the server first
a.chat('/casino remove');
check(!!await waitLine(a, /Removed/), 'table removed');
await wait(800);
check(!Object.values(a.entities).some(e => e.name === 'interaction' && e.position.distanceTo(center) < 5), 'no seats left');

console.log(failures() ? `${failures()} FAILED` : 'ALL PASSED');
a.quit(); c.quit();
await wait(500);
process.exit(failures() ? 1 : 0);
