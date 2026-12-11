// End-to-end check of the PlaceholderAPI placeholders (needs PlaceholderAPI on the test server):
// the jackpot, a player's own totals, and the leaderboards, read with /papi parse.
import { wait, say, check, failures, join, waitLine, amount, balance, SET_MONEY } from './lib.mjs';

const give = (name, n) => say(SET_MONEY.replace('{player}', name).replace('{amount}', String(n)));
const a = await join('Holder');
say('op Holder');
give('Holder', 10000);
await wait(1500);

const parse = async text => {
  a.lines = [];
  a.chat(`/papi parse me ${text}`);
  const l = await waitLine(a, /^\[\[|.+/, 3000);
  return l;
};

const jackpot = await parse('J=%luckycasino_jackpot_raw%');
check(/^J=\d+$/.test(jackpot ?? ''), `jackpot raw: ${jackpot}`);

// Play two spins, then the totals follow.
a.chat('/casino slot');
const win = await new Promise(r => a.once('windowOpen', r));
for (let i = 0; i < 2; i++) {
  a.lines = [];
  await a.clickWindow(44, 0, 0);
  await waitLine(a, /You won|No win this time/, 8000);
  await wait(600);
}
a.closeWindow(win);
await wait(300);
a.lines = [];
a.chat('/casino me');
const me = await waitLine(a, /This week: (\d+) rounds, bet ¥[0-9,]+, ([+-])(¥[0-9,]+)/, 3000);
const [, plays, sign, net] = me.match(/This week: (\d+) rounds, bet ¥[0-9,]+, ([+-])(¥[0-9,]+)/);
const p = await parse('P=%luckycasino_week_plays% N=%luckycasino_week_net_raw% T=%luckycasino_today_bet_raw%');
// Today's bets: at least this run's two ¥10 spins, at most the week's (earlier days are not today).
const today = Number(p.match(/T=(\d+)/)?.[1] ?? -1);
check(p.startsWith(`P=${plays} N=${sign === '-' ? '-' : ''}${amount(net)} `) && today >= 20 && today <= Number(plays) * 10, `own totals: ${p}`);

const top = await parse('%luckycasino_top_week_1_name%|%luckycasino_top_week_11_name%|%luckycasino_top_best_9_name%');
check(/^\S+\|%luckycasino_top_week_11_name%\|\S+$/.test(top ?? ''), `leaderboard placeholders: ${top}`);

console.log(failures() ? `${failures()} FAILED` : 'all passed');
a.quit();
process.exit(failures() ? 1 : 0);
