// End-to-end check of the leaderboards: rounds are counted per player, /casino me and /casino top agree with
// the money, and a leaderboard placed in the world answers a click. Same server as slots.mjs.
import { wait, say, check, failures, join, waitLine, amount, balance, SET_MONEY } from './lib.mjs';

const give = (name, n) => say(SET_MONEY.replace('{player}', name).replace('{amount}', String(n)));
const signed = s => (s.startsWith('-') ? -1 : 1) * amount(s);

const a = await join('HighRoller');
const b = await join('LowRoller');
say('op HighRoller');
give('HighRoller', 50000);
give('LowRoller', 50000);
await wait(1500);

const me = async bot => {
  bot.lines = [];
  bot.chat('/casino me');
  const l = await waitLine(bot, /This week: (\d+) rounds, bet ¥[0-9,]+, ([+-]¥[0-9,]+)/, 4000);
  if (!l) return null;
  const m = l.match(/This week: (\d+) rounds, bet ¥[0-9,]+, ([+-]¥[0-9,]+)/);
  return { plays: Number(m[1]), net: signed(m[2]) };
};

// Each plays some spins in the slots menu.
const spin = async (bot, n) => {
  const start = await me(bot);
  const money = await balance(bot);
  bot.chat('/casino slot');
  const win = await new Promise(r => bot.once('windowOpen', r));
  for (let i = 0; i < n; i++) {
    bot.lines = [];
    await bot.clickWindow(31, 0, 0);
    await waitLine(bot, /You won|No win this time/, 8000);
    await wait(600);
  }
  bot.closeWindow(win);
  const end = await me(bot);
  const change = (await balance(bot)) - money;
  check(end && end.plays === (start?.plays ?? 0) + n, `${bot.username}: ${n} rounds counted (${end?.plays})`);
  check(end && end.net - (start?.net ?? 0) === change, `${bot.username}: /casino me net matches the money (${change})`);
  return end;
};
const ra = await spin(a, 6);
const rb = await spin(b, 4);

// /casino top week lists both, in order of net.
a.lines = [];
a.chat('/casino top');
check(!!await waitLine(a, /This week's biggest winners/, 3000), 'top header');
const rows = [];
for (let i = 0; i < 10; i++) {
  const l = await waitLine(a, /^\d+\. \S+ [+-]¥/, 1500);
  if (!l) break;
  rows.push(l);
}
const names = rows.map(r => r.split(' ')[1]).filter(n => n === 'HighRoller' || n === 'LowRoller');
// The list shows ten at most and the week's stats pile up over runs, so a bot may be below the cut:
// then it must not have beaten the last row shown.
const lastNet = rows.length ? signed(rows[rows.length - 1].match(/([+-]¥[0-9,]+)/)[1]) : Infinity;
const ours = [['HighRoller', ra?.net], ['LowRoller', rb?.net]];
const expected = ours.filter(x => rows.length < 10 || x[1] >= lastNet || names.includes(x[0]))
  .sort((x, y) => y[1] - x[1] || x[0].localeCompare(y[0])).map(x => x[0]);
check(JSON.stringify(names) === JSON.stringify(expected), `top order ${names} (expected ${expected})`);

// A leaderboard in the world: right-click lists this week's winners.
say('tp HighRoller -40.5 -60 3.5 180 0');
await wait(1200);
await a.look(Math.PI, -0.75, true);
await wait(500);
a.lines = [];
a.chat('/casino place top');
check(!!await waitLine(a, /Placed a leaderboard/), 'leaderboard placed');
await wait(1500);
const box = Object.values(a.entities).find(e => e.name === 'interaction' && e.position.distanceTo(a.entity.position) < 5);
const sign = Object.values(a.entities).find(e => e.name === 'text_display' && e.position.distanceTo(a.entity.position) < 6);
check(!!box && !!sign, 'leaderboard has a sign and a click box');
if (box) {
  a.lines = [];
  a.activateEntity(box);
  check(!!await waitLine(a, /This week's biggest winners/, 3000), 'right-click shows the week');
  a.attack(box);
  check(!!await waitLine(a, /Biggest single wins/, 3000), 'left-click shows the biggest wins');
  await a.lookAt(box.position.offset(0, 1, 0), true);
  await wait(300);
  a.lines = [];
  a.chat('/casino remove');
  check(!!await waitLine(a, /Removed/), 'leaderboard removed');
}

// The VIP board in the same place: right-click shows your VIP rank, left-click the all-time winners.
await a.look(Math.PI, -0.75, true);
await wait(500);
a.lines = [];
a.chat('/casino place vip');
check(!!await waitLine(a, /Placed a VIP board/), 'VIP board placed');
await wait(1500);
const vbox = Object.values(a.entities).find(e => e.name === 'interaction' && e.position.distanceTo(a.entity.position) < 5);
const texts = Object.values(a.entities).filter(e => e.name === 'text_display' && e.position.distanceTo(a.entity.position) < 6);
check(!!vbox && texts.length >= 8, `VIP board has click boxes and text (${texts.length})`);
if (vbox) {
  a.lines = [];
  a.activateEntity(vbox);
  check(!!await waitLine(a, /Lucky Casino VIP/, 3000), 'right-click shows the VIP rank');
  a.attack(vbox);
  check(!!await waitLine(a, /Biggest winners of all time/, 3000), 'left-click shows the all-time winners');
  await a.lookAt(vbox.position.offset(0, 1, 0), true);
  await wait(300);
  a.lines = [];
  a.chat('/casino remove');
  check(!!await waitLine(a, /Removed/), 'VIP board removed');
}

console.log(failures() ? `${failures()} FAILED` : 'all passed');
a.quit();
b.quit();
process.exit(failures() ? 1 : 0);
