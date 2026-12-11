// End-to-end check of a player's records: /casino stats by game, VIP ranks and their rebate, big wins told to
// everyone, and the play log. Lowers the VIP and big-win thresholds in config.yml for the run, then puts it back.
import fs from 'node:fs';
import { wait, say, check, failures, join, waitLine, balance, amount, SET_MONEY } from './lib.mjs';

const CONFIG = `${process.env.SERVER}/plugins/LuckyCasino/config.yml`;
const original = fs.readFileSync(CONFIG, 'utf8');
const strip = s => s.replace(/\n(announce|log|vip):\n(  .*\n|\s*#.*\n|\s*\n)*/g, '\n');
fs.writeFileSync(CONFIG, strip(original) + `
announce:
  min-win: 1
  multiplier: 0
log:
  enabled: true
  keep-days: 90
vip:
  enabled: true
  announce: true
  ranks:
    - { id: bronze, name: "<#d08a4a>Bronze", bet: 30, rebate: 0.5 }
    - { id: silver, name: "<#d0d6dc>Silver", bet: 1000000000, rebate: 0.4 }
`);

const name = 'Vip' + Math.floor(Math.random() * 1e6);
const a = await join(name);
const b = await join('Onlooker');
const seen = [];
a.on('message', m => seen.push(m.toString()));
say('op Onlooker');
say(SET_MONEY.replace('{player}', name).replace('{amount}', '50000'));
await wait(1000);
b.lines = [];
b.chat('/casino reload');
check(!!await waitLine(b, /Reloaded|再読み込み/, 5000), 'reloaded with low thresholds');

// Spin until the rank comes and a round is won (told to everyone).
a.chat('/casino slot');
const win = await new Promise(r => a.once('windowOpen', r));
let ranked = false, wins = 0, spins = 0;
a.lines = [];
for (; spins < 40 && (!ranked || wins === 0); spins++) {
  await a.clickWindow(44, 0, 0);
  const l = await waitLine(a, /You won|No win this time/, 8000);
  if (l && /You won/.test(l)) wins++;
  await wait(500);
  if (seen.some(x => /VIP rank up!/.test(x))) ranked = true;
}
a.closeWindow(win);
check(ranked, `VIP rank reached after ${spins} spins`);
check(wins > 0 ? !!b.lines.find(l => new RegExp(`BIG WIN! ${name} won`).test(l)) : true, 'a win is told to everyone');
check(!!b.lines.find(l => new RegExp(`${name} is now Bronze VIP`).test(l)), 'the new rank is told to everyone');

// /casino vip shows the rank. Rebates are on a week's net loss and come the week after: a new player has none
// to take yet, and a rank reached this week only counts from next week.
a.lines = [];
a.chat('/casino vip');
check(!!await waitLine(a, /Your rank: Bronze/, 3000), '/casino vip shows the rank');
check(!!await waitLine(a, /No rebate waiting from last week/, 3000), 'nothing from last week');
const so = await waitLine(a, /This week so far: (¥[0-9,]+)/, 3000);
a.lines = [];
a.chat('/casino me');
const wk = await waitLine(a, /This week: \d+ rounds, bet ¥[0-9,]+, ([+-])(¥[0-9,]+)/, 3000);
const m = wk?.match(/([+-])(¥[0-9,]+)/);
const down = m && m[1] === '-' ? amount(m[2]) : 0;
// The rank came during this week, so this week is paid at the rate held when the week began: none.
check(so && amount(so.match(/¥[0-9,]+/)[0]) === 0, `no rebate for a week begun without a rank (${so}, down ${down})`);
a.lines = [];
a.chat('/casino vip claim');
check(!!await waitLine(a, /No rebate waiting/, 3000), 'nothing to take this week');
const waiting = null;

// /casino stats: by game.
a.lines = [];
a.chat('/casino stats');
check(!!await waitLine(a, new RegExp(`Casino record: ${name}`), 3000), 'stats header');
check(!!await waitLine(a, /This week: \d+ rounds/, 3000), 'stats this week');
check(!!await waitLine(a, /VIP: Bronze/, 3000), 'stats VIP');
const slots = await waitLine(a, /Slots (\d+) rounds, won/, 3000);
check(slots && Number(slots.match(/Slots (\d+) rounds/)[1]) === spins, `stats by game (${slots})`);

// Someone else's, and the play log, for admins only.
a.lines = [];
a.chat('/casino stats Onlooker');
check(!!await waitLine(a, /permission/i, 3000), 'others\' stats need permission');
b.lines = [];
b.chat(`/casino stats ${name}`);
check(!!await waitLine(b, new RegExp(`Casino record: ${name}`), 3000), 'admin sees others\' stats');
b.lines = [];
b.chat(`/casino log ${name} 5`);
check(!!await waitLine(b, new RegExp(`Play log: ${name}`), 5000), 'play log header');
const logLines = [];
for (let i = 0; i < 5; i++) { const l = await waitLine(b, /Slots bet ¥10|rebate vip/, 1500); if (l) logLines.push(l); }
const want = Math.min(5, spins + (waiting ? 1 : 0));
check(logLines.length === want, `play log lines (${logLines.length} of ${want})`);
const day = new Date().toLocaleDateString('sv');
const csv = fs.readFileSync(`${process.env.SERVER}/plugins/LuckyCasino/logs/${day}.csv`, 'utf8').trim().split('\n');
check(csv[0] === 'time,player,uuid,event,game,bet,paid,net,world,x,y,z', 'csv header');
check(csv.filter(l => l.includes(`,${name},`) && l.includes(',round,slot,')).length === spins, 'every spin in the csv');

fs.writeFileSync(CONFIG, original);
b.chat('/casino reload');
await wait(1000);
console.log(failures() ? `${failures()} FAILED` : 'all passed');
a.quit();
b.quit();
process.exit(failures() ? 1 : 0);
