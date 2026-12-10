// End-to-end check of the slots: the menu, a machine in the world, money and the resource pack.
// Needs a test server with Vault, an economy plugin whose console command is given in GIVE
// (default: Ballast Economy), and LuckyCasino. The server reads console commands from the file in CMDS.
import mineflayer from 'mineflayer';
import fs from 'node:fs';
import crypto from 'node:crypto';

const PORT = Number(process.env.PORT || 25670);
const CMDS = process.env.CMDS;
const VERSION = process.env.BOT_VERSION || '1.21.8';
const SET_MONEY = process.env.SET_MONEY || 'ballast set {player} {amount}';
const wait = ms => new Promise(r => setTimeout(r, ms));
const say = c => fs.appendFileSync(CMDS, c + '\n');
let failed = 0;
const check = (ok, what) => { console.log(`${ok ? 'ok  ' : 'FAIL'} ${what}`); if (!ok) failed++; };

const flatText = n => {
  if (n == null) return '';
  if (typeof n !== 'object') return '';
  if (n.type === 'string') return n.value;
  if (n.type === 'compound') return flatText(n.value.text) + flatText(n.value.extra);
  if (n.type === 'list') return n.value.value.map(v => flatText({ type: n.value.type, value: v })).join('');
  return Object.values(n).map(flatText).join('');
};
const join = name => new Promise((ok, fail) => {
  const b = mineflayer.createBot({ host: '127.0.0.1', port: PORT, username: name, version: VERSION, auth: 'offline' });
  b.lines = [];
  b.on('message', m => { const t = m.toString(); if (t.trim()) { b.lines.push(t); console.log(`  [${name}] ${t}`); } });
  // Action bar text arrives as an NBT text component; mineflayer does not read it on 1.21.8.
  b._client.on('action_bar', p => { const t = flatText(p.text); b.lines.push(t); console.log(`  [${name} action bar] ${t}`); });
  b._client.on('add_resource_pack', p => { b.pack = p; });
  b.once('spawn', () => ok(b));
  b.once('kicked', r => fail(new Error('kicked ' + JSON.stringify(r))));
});
const waitLine = async (b, re, ms = 5000) => {
  for (let t = 0; t < ms; t += 100) {
    const i = b.lines.findIndex(l => re.test(l));
    if (i >= 0) return b.lines.splice(0, i + 1).pop();
    await wait(100);
  }
  return null;
};
const amount = s => Number(s.replace(/[^0-9]/g, ''));
const balance = async b => { b.lines = []; b.chat('/bal'); const l = await waitLine(b, /[¥0-9]/); return l ? amount(l.match(/¥[0-9,]+/)?.[0] ?? '') : NaN; };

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
let won = 0, spins = 0;
for (let i = 0; i < 15; i++) {
  a.lines = [];
  await a.clickWindow(31, 0, 0);
  const l = await waitLine(a, /You won|No win/, 6000);
  if (!l) { check(false, `spin ${i} gave a result`); break; }
  spins++;
  if (/You won/.test(l)) won += amount(l.match(/won ¥?([0-9,]+)/)[1]);
  await wait(600);
}
// Change the bet and spin once more.
await a.clickWindow(42, 0, 0);
await wait(300);
a.lines = [];
await a.clickWindow(31, 0, 0);
let l = await waitLine(a, /You won|No win/, 6000);
spins++;
if (l && /You won/.test(l)) won += amount(l.match(/won ¥?([0-9,]+)/)[1]);
await wait(700);
// Close while it spins: paid at once.
a.lines = [];
await a.clickWindow(31, 0, 0);
await wait(150);
a.closeWindow(win);
l = await waitLine(a, /You won|No win/, 1500);
check(!!l, 'closing mid-spin settles at once');
if (l && /You won/.test(l)) won += amount(l.match(/won ¥?([0-9,]+)/)[1]);
spins++;
const bets = 15 * 10 + 50 + 50;
const after = await balance(a);
check(after === start - bets + won, `money adds up: ${start} - ${bets} + ${won} = ${after}`);

// A machine in the world. First clear any left by an earlier run.
say('tp SlotTester 0.5 -60 0.5 180 0');
say('tp Bystander 1.5 -60 0.5 180 0');
await wait(1000);
for (const old of Object.values(a.entities).filter(e => e.name === 'interaction')) {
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
const parts = Object.values(a.entities).filter(e => ['item_display', 'block_display', 'text_display', 'interaction'].includes(e.name));
check(parts.filter(e => e.name === 'item_display').length === 9, `9 symbol cells (${parts.length} parts in all)`);
const hit = parts.find(e => e.name === 'interaction');
check(!!hit, 'clickable part');

a.lines = [];
a.attack(hit);
check(!!await waitLine(a, /Money: ¥[0-9,]+ +Bet: ¥100/), 'left-click changes the bet and shows money and bet');
await wait(300);

const before = await balance(a);
a.lines = []; c.lines = [];
a.activateEntity(hit);
await wait(300);
c.activateEntity(c.entities[hit.id] ?? hit);
check(!!await waitLine(c, /Someone is playing/, 2000), 'a second player is turned away while it spins');
l = await waitLine(a, /You won|No win/, 6000);
check(!!l, 'machine spin gives a result');
const got = l && /You won/.test(l) ? amount(l.match(/won ¥?([0-9,]+)/)[1]) : 0;
await wait(300);
check(await balance(a) === before - 100 + got, 'machine takes the bet and pays');

a.lines = [];
a.chat('/casino reload');
check(!!await waitLine(a, /Reloaded/), 'reload');
await wait(1000);

await a.lookAt(hit.position.offset(0, 0.7, 0), true);
a.lines = [];
a.chat('/casino remove');
check(!!await waitLine(a, /Removed/), 'machine removed');
await wait(800);
check(!Object.values(a.entities).some(e => ['item_display', 'block_display', 'text_display', 'interaction'].includes(e.name)), 'no parts left');

console.log(failed ? `${failed} FAILED` : 'ALL PASSED');
a.quit(); c.quit();
await wait(500);
process.exit(failed ? 1 : 0);
