// End-to-end check of the slots: the menu, a machine in the world, money and the resource pack.
// Needs a test server with Vault, an economy plugin whose console command is given in SET_MONEY
// (default: Ballast Economy), and LuckyCasino. The server reads console commands from the file in CMDS.
import crypto from 'node:crypto';
import { wait, say, check, failures, join, waitLine, amount, balance, SET_MONEY, net } from './lib.mjs';

const a = await join('SlotTester');
const c = await join('Bystander');
say('difficulty peaceful');
say('op SlotTester');
say(SET_MONEY.replace('{player}', 'SlotTester').replace('{amount}', '10000'));
await wait(1500);

// Resource pack: offered on join, served with the hash it was offered with.
check(a.pack && /\/luckycasino\.zip$/.test(a.pack.url), `pack offered (${a.pack?.url})`);
if (a.pack) {
  const body = Buffer.from(await (await fetch(a.pack.url.replace('localhost', '127.0.0.1'))).arrayBuffer());
  check(crypto.createHash('sha1').update(body).digest('hex') === a.pack.hash, 'pack download matches its hash');
}

a.lines = [];
a.chat('/casino odds');
check(!!await waitLine(a, /return 95\.8%/), '/casino odds shows the 95.8% return');

// Menu: spins, each costs the bet, wins are paid.
const start = await balance(a);
check(start === 10000, `starting money ${start}`);
a.chat('/casino slot');
const win = await new Promise(r => a.once('windowOpen', r));
check(win.slots.length >= 45, 'menu opened');
await wait(300);
const symbolsShown = [3, 4, 5, 12, 13, 14, 21, 22, 23].every(i => win.slots[i]);
check(symbolsShown, 'the 3x3 window shows symbols');
// Each result says what the spin did to the money ("Win +¥30", "Loss -¥10").
let total = 0, spins = 0;
for (let i = 0; i < 15; i++) {
  a.lines = [];
  await a.clickWindow(44, 0, 0);
  const l = await waitLine(a, /^(Win \+|Loss -)/, 6000);
  if (!l) { check(false, `spin ${i} gave a result`); break; }
  spins++;
  total += net(l);
  await wait(600);
}
// Change the bet and spin once more.
await a.clickWindow(42, 0, 0);
await wait(300);
a.lines = [];
await a.clickWindow(44, 0, 0);
let l = await waitLine(a, /^(Win \+|Loss -)/, 6000);
spins++;
if (l) total += net(l);
await wait(700);
// Close while it spins: paid at once.
a.lines = [];
await a.clickWindow(44, 0, 0);
await wait(150);
a.closeWindow(win);
l = await waitLine(a, /^(Win \+|Loss -)/, 1500);
check(!!l, 'closing mid-spin settles at once');
if (l) total += net(l);
spins++;
const after = await balance(a);
check(after === start + total, `money adds up: ${start} + (${total}) = ${after}`);

// A machine in the world. First clear any left by an earlier run.
say('tp SlotTester 0.5 -60 -48.5 180 0');
say('tp Bystander 1.5 -60 -48.5 180 0');
await wait(1000);
// Only this spot: other tables on the server (someone may be using them) are left alone.
const SPOT = { x: 0.5, z: -46.5 }; // away from tables kept around z 5 for people to try
const near = e => Math.hypot(e.position.x - SPOT.x, e.position.z - SPOT.z) < 2.2;
for (const old of Object.values(a.entities).filter(e => e.name === 'interaction' && near(e))) {
  await a.lookAt(old.position.offset(0, 0.7, 0), true);
  a.chat('/casino remove');
  await wait(500);
}
await a.look(Math.PI, -0.9, true);
await wait(300);
a.lines = [];
a.chat('/casino place slot');
check(!!await waitLine(a, /Placed/), 'machine placed');
await wait(1000);
const parts = Object.values(a.entities).filter(e => ['item_display', 'block_display', 'text_display', 'interaction'].includes(e.name) && near(e));
check(parts.filter(e => e.name === 'item_display').length === 9, `9 symbol cells (${parts.length} parts in all)`);
const hit = parts.filter(e => e.name === 'interaction').sort((p, q) => q.position.y - p.position.y)[0]; // the machine, not a button
check(!!hit, 'clickable part');

a.lines = [];
a.attack(hit);
check(!!await waitLine(a, /Balance ¥[0-9,]+.*Bet ¥100/), 'left-click changes the bet and shows money and bet');
await wait(300);

const before = await balance(a);
a.lines = []; c.lines = [];
a.activateEntity(hit);
await wait(300);
c.activateEntity(c.entities[hit.id] ?? hit);
check(!!await waitLine(c, /Someone is playing/, 2000), 'a second player is turned away while it spins');
l = await waitLine(a, /^(Win \+|Loss -)/, 6000);
check(!!l, 'machine spin gives a result');
await wait(300);
check(await balance(a) === before + (l ? net(l) : 0), 'machine takes the bet and pays');

a.lines = [];
a.chat('/casino reload');
check(!!await waitLine(a, /Reloaded/), 'reload');
await wait(1000);

await a.lookAt(hit.position.offset(0, 0.7, 0), true);
a.lines = [];
a.chat('/casino remove');
check(!!await waitLine(a, /Removed/), 'machine removed');
await wait(800);
check(!Object.values(a.entities).some(e => ['item_display', 'block_display', 'text_display', 'interaction'].includes(e.name) && near(e)), 'no parts left');

console.log(failures() ? `${failures()} FAILED` : 'ALL PASSED');
a.quit(); c.quit();
await wait(500);
process.exit(failures() ? 1 : 0);
