// The chip menu and /casino bet: one amount for every game, chosen in a menu or by command; chat has the casino's mark.
import { wait, say, join, waitLine, check, failures, SET_MONEY } from './lib.mjs';

const a = await join('Chipper');
say(SET_MONEY.replace('{player}', 'Chipper').replace('{amount}', '100000'));
await wait(1500);

a.chat('/casino bet');
const win = await Promise.race([new Promise(r => a.once('windowOpen', r)), wait(3000).then(() => null)]);
check(!!win, 'the chip menu opens');
if (win) {
  await wait(300);
  const chips = win.slots.slice(0, win.inventoryStart).filter(i => i && i.customName);
  check(chips.length >= 5, `chips in the menu (${chips.length})`);
  // Third chip in the row: the chips sit in the second row, centred.
  const first = win.slots.findIndex((i, n) => n >= 9 && n < 18 && i && i.customName);
  a.lines = [];
  await a.clickWindow(first + 2, 0, 0);
  check(!!await waitLine(a, /Your bet is now ¥100 at every game/, 3000), 'picking a chip sets the bet');
}
await wait(500);
a.lines = [];
a.chat('/casino bet 500');
check(!!await waitLine(a, /Your bet is now ¥500/, 3000), '/casino bet 500');
check(a.raw.some(l => l.startsWith('[Casino] ')), 'chat carries the casino mark');
a.lines = [];
a.chat('/casino bet 123');
check(!!await waitLine(a, /Pick one of: ¥10, ¥50/, 3000), 'an amount not in the list is refused with the list');

// The same amount at another game: the slot menu shows it.
a.chat('/casino slot');
const slot = await Promise.race([new Promise(r => a.once('windowOpen', r)), wait(3000).then(() => null)]);
const text = o => JSON.stringify(o ?? '');
check(!!slot && slot.slots.some(i => i && /500/.test(text(i.customName)) && /Bet|bet/.test(text(i.customName))), 'the slot menu bets the chosen ¥500');
if (slot) a.closeWindow(slot);
a.chat('/casino bet 10');
await wait(500);
a.quit();
console.log(failures() ? `${failures()} FAILED` : 'all passed');
process.exit(failures() ? 1 : 0);
