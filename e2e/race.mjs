// End-to-end check of horse racing: a bet in the menu, the race, the payout at the horse's odds; then a table in
// the world with its bell. Same server as slots.mjs.
import { wait, say, check, failures, join, waitLine, amount, balance, SET_MONEY, tallest, net } from './lib.mjs';

const give = (name, n) => say(SET_MONEY.replace('{player}', name).replace('{amount}', String(n)));
const RESULT = /^(?:Win \+¥[0-9,]+|Loss -¥[0-9,]+|Push) \| (\d) (\S+) wins/;
const ODDS = [2, 3, 4, 5, 7];

const a = await join('Punter2');
say('op Punter2');
give('Punter2', 100000);
await wait(1500);

a.lines = [];
a.chat('/casino odds');
check(!!await waitLine(a, /Horse racing: five horses at 2, 3, 4, 5 and 7 to 1\. Every horse's bet keeps 7\.0%/, 3000), '/casino odds shows racing');

// Menu: ¥10 on horse 3 (row 2), then the race.
let start = await balance(a);
a.chat('/casino race');
const win = await new Promise(r => a.once('windowOpen', r));
check(win.slots[18]?.count === 3, 'horse 3 sits in the third row');
a.lines = [];
await a.clickWindow(18, 0, 0);
await waitLine(a, /Your bets: ¥10/, 3000);
await a.clickWindow(53, 0, 0);
let l = await waitLine(a, RESULT, 20000);
check(!!l, `menu race: ${l}`);
if (l) {
  const m = l.match(RESULT);
  const paid = net(l) + 10; // what came back on the ¥10 bet
  check(paid === (Number(m[1]) === 3 ? 10 * (ODDS[2] + 1) : 0), `pays 4:1 only when 3 wins (winner ${m[1]}, paid ${paid})`);
  await wait(300);
  check(await balance(a) === start - 10 + paid, 'menu money adds up');
}
a.closeWindow(win);

// Table.
say('tp Punter2 -110.5 -60 3.5 180 0');
await wait(1200);
await a.look(Math.PI, -0.75, true);
await wait(500);
a.lines = [];
a.chat('/casino place race');
check(!!await waitLine(a, /Placed a horse racing table/), 'race table placed');
await wait(1500);
const parts = Object.values(a.entities).filter(e => e.name === 'interaction' && e.position.distanceTo(a.entity.position) < 5);
const bell = tallest(parts);
const cells = parts.filter(e => e !== bell).sort((p, q) => p.position.distanceTo(a.entity.position) - q.position.distanceTo(a.entity.position));
check(cells.length >= 5, `bet boxes (${cells.length})`);
start = await balance(a);
a.lines = [];
a.activateEntity(cells[0]);
const placed = await waitLine(a, /Your bets: ¥/, 3000);
check(!!placed, `chip on a horse: ${placed}`);
a.activateEntity(bell);
l = await waitLine(a, RESULT, 25000);
check(!!l, `table race: ${l}`);
if (l) {
  const m = l.match(RESULT);
  const paid = net(l) + 10; // what came back on the ¥10 bet
  await wait(300);
  check(await balance(a) === start - 10 + paid, `table money adds up (paid ${paid})`);
}
await wait(6000);
await a.lookAt(bell.position.offset(0, 0.1, 0), true);
await wait(300);
a.lines = [];
a.chat('/casino remove');
check(!!await waitLine(a, /Removed/), 'race table removed');

console.log(failures() ? `${failures()} FAILED` : 'all passed');
a.quit();
process.exit(failures() ? 1 : 0);
