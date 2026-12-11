// End-to-end check of the limits on play: a player's own daily loss limit (lowered at once, raised only
// tomorrow), a break, and the server's daily betting limit. Needs SERVER, the test server's folder, for the
// server limit; puts config.yml back afterwards.
import fs from 'node:fs';
import { wait, say, check, failures, join, waitLine, balance, SET_MONEY } from './lib.mjs';

const CONFIG = `${process.env.SERVER}/plugins/LuckyCasino/config.yml`;
const original = fs.readFileSync(CONFIG, 'utf8');
const give = (name, n) => say(SET_MONEY.replace('{player}', name).replace('{amount}', String(n)));
const suffix = Date.now() % 100000;

const a = await join('Careful' + suffix);
const c = await join('Capped' + suffix);
say(`op ${a.username}`);
give(a.username, 10000);
give(c.username, 10000);
await wait(1500);

// Spins ¥10 slots in the menu until one is refused or n spins are done; returns the refusal line or null.
const spinUntilRefused = async (bot, n, refusal) => {
  bot.chat('/casino slot');
  const win = await new Promise(r => bot.once('windowOpen', r));
  let refused = null, spins = 0;
  for (let i = 0; i < n && !refused; i++) {
    bot.lines = [];
    await bot.clickWindow(44, 0, 0);
    const l = await waitLine(bot, new RegExp(`You won|No win this time|${refusal.source}|You need`), 8000);
    if (l && refusal.test(l)) refused = l;
    else spins++;
    await wait(600);
  }
  bot.closeWindow(win);
  return { refused, spins };
};

a.lines = [];
a.chat('/casino limit');
check(!!await waitLine(a, /You have no daily loss limit/, 3000), 'no limit at first');
a.chat('/casino limit 30');
check(!!await waitLine(a, /Your daily loss limit is now ¥30/, 3000), 'limit set to ¥30');

// Chips on the roulette layout count as lost until the spin, so luck plays no part: three ¥10 chips go down,
// the fourth is refused. Asking to raise the limit only takes effect tomorrow, so the next chip is refused too.
const before = await balance(a);
a.chat('/casino roulette');
const rwin = await new Promise(r => a.once('windowOpen', r));
await wait(500);
const chip = async () => {
  a.lines = [];
  await a.clickWindow(16, 0, 0);
  const l = await waitLine(a, /loss limit|Bet ¥/, 3000);
  await wait(300);
  return l && /your own daily loss limit/.test(l) ? l : null;
};
let placed = 0, refused = null;
for (let i = 0; i < 5 && !refused; i++) { refused = await chip(); if (!refused) placed++; }
check(!!refused && placed === 3, `three chips, then refused (${placed}): ${refused}`);
a.lines = [];
a.chat('/casino limit 1000');
check(!!await waitLine(a, /goes up to ¥1,000 tomorrow/, 3000), 'raising waits until tomorrow');
check(!!await chip(), 'still refused after asking to raise it');
a.closeWindow(rwin);
await wait(1500);
check(await balance(a) === before, 'chips given back on closing');

// A break: nothing at all until it ends.
a.lines = [];
a.chat('/casino pause 1');
check(!!await waitLine(a, /on a break from the casino for 1h 0m|on a break from the casino for 60m/, 3000), 'break started');
const r3 = await spinUntilRefused(a, 1, /taking a break from the casino/);
check(!!r3.refused, `a bet on a break is refused: ${r3.refused}`);

// Server limit: ¥50 a day.
fs.writeFileSync(CONFIG, original.replace(/  daily-bet: 0\n/, '  daily-bet: 50\n'));
a.lines = [];
a.chat('/casino reload');
check(!!await waitLine(a, /Reloaded/, 5000), 'reloaded with a daily betting limit of ¥50');
const r4 = await spinUntilRefused(c, 10, /server's daily betting limit of ¥50/);
check(!!r4.refused && r4.spins === 5, `five ¥10 spins, then refused (${r4.spins}): ${r4.refused}`);

fs.writeFileSync(CONFIG, original);
a.chat('/casino reload');
await waitLine(a, /Reloaded/, 5000);

console.log(failures() ? `${failures()} FAILED` : 'all passed');
a.quit();
c.quit();
process.exit(failures() ? 1 : 0);
