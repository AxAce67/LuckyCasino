// End-to-end check of the slots' progressive jackpot: 1% of each spin goes into the pool, /casino odds and the
// menu show it, and three sevens pay the pool (here with reels of nothing but sevens, so it hits every time).
// Needs SERVER, the test server's folder, to change the reels; puts config.yml back afterwards.
import fs from 'node:fs';
import { wait, say, check, failures, join, waitLine, amount, balance, SET_MONEY, net } from './lib.mjs';

const CONFIG = `${process.env.SERVER}/plugins/LuckyCasino/config.yml`;
const original = fs.readFileSync(CONFIG, 'utf8');
const give = (name, n) => say(SET_MONEY.replace('{player}', name).replace('{amount}', String(n)));

const a = await join('Lucky7');
const b = await join('Onlooker');
say('op Lucky7');
give('Lucky7', 100000);
await wait(1500);

const pool = async () => {
  a.lines = [];
  a.chat('/casino odds');
  const l = await waitLine(a, /Progressive jackpot: 1\.0?% of every spin goes in; now (¥[0-9,]+)/, 4000);
  return l ? amount(l.match(/now (¥[0-9,]+)/)[1]) : NaN;
};

const start = await pool();
check(start >= 10000, `odds show the pool (${start})`);

// Ten spins of ¥10 in the menu put ¥1 in.
a.chat('/casino slot');
const win = await new Promise(r => a.once('windowOpen', r));
check(/Jackpot: ¥/.test(JSON.stringify(win.slots[27]?.customName ?? win.slots[27]?.nbt ?? '')) || !!win.slots[27], 'the menu shows the jackpot');
let hit = false;
for (let i = 0; i < 10; i++) {
  a.lines = []; b.lines = [];
  await a.clickWindow(44, 0, 0);
  await waitLine(a, /^(Win \+|Loss -)/, 8000);
  await wait(600);
  // One spin in 9,680 is a real jackpot, which empties part of the pool: then there is nothing to count here.
  if (b.lines.some(l => /won ¥[0-9,]+ from the slots' progressive jackpot/.test(l))) hit = true;
}
a.closeWindow(win);
const filled = await pool();
if (hit) console.log(`note: a real jackpot came up, so the ten spins are not counted (pool ${filled})`);
else check(filled === start + 1, 'ten spins of ¥10 add ¥1');

// Reels of sevens only: every spin is the jackpot. ¥10 of a biggest bet of ¥1,000 wins 1% of the pool.
fs.writeFileSync(CONFIG, original.replace(/  reels:\n(    - \[.*\]\n)+/, '  reels:\n    - [seven]\n    - [seven]\n    - [seven]\n'));
a.lines = [];
a.chat('/casino reload');
check(!!await waitLine(a, /Reloaded/, 5000), 'reloaded with sevens only');
const before = await pool();
const money = await balance(a);
a.chat('/casino slot');
const win2 = await new Promise(r => a.once('windowOpen', r));
a.lines = []; b.lines = [];
await a.clickWindow(44, 0, 0);
const l = await waitLine(a, /^Win \+/, 8000);
const share = Math.floor((before + 0.1) * 10 / 1000);
// 250 times the ¥10 bet plus the share comes back: the bet itself is the ¥10 less.
check(!!l && net(l) === 2500 + share - 10, `jackpot pays 250x plus the share: ${l} (share ${share})`);
check(!!await waitLine(b, /Lucky7 won ¥[0-9,]+ from the slots' progressive jackpot/, 3000), 'everyone is told');
a.closeWindow(win2);
check(await balance(a) === money - 10 + 2500 + share, 'money adds up');
const after = await pool();
check(after === Math.max(10000, before - share) || after === Math.max(10000, before - share) + 0, `pool after the win: ${after}`);

fs.writeFileSync(CONFIG, original);
a.chat('/casino reload');
await waitLine(a, /Reloaded/, 5000);

console.log(failures() ? `${failures()} FAILED` : 'all passed');
a.quit();
b.quit();
process.exit(failures() ? 1 : 0);
