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
// The + and - buttons: one step up twice, ten steps down once is refused below one step... then 120 by hand.
await wait(500);
a.chat('/casino bet');
const fine = await Promise.race([new Promise(r => a.once('windowOpen', r)), wait(3000).then(() => null)]);
if (fine) {
  await wait(300);
  await a.clickWindow(23, 0, 0); // +1 step (10 here)
  await wait(200);
  await a.clickWindow(23, 0, 0);
  await wait(200);
  // A new title reopens the window on the client: read whichever is open now.
  const now = a.currentWindow ?? fine;
  const shown = JSON.stringify(now.slots[22]?.customName ?? '');
  check(/120/.test(shown), '+ twice: ¥120 in the middle');
  check(/120/.test(JSON.stringify(now.title ?? '')), `the title shows ¥120 (${JSON.stringify(now.title ?? '').slice(0, 120)})`);
  a.lines = [];
  a.closeWindow(now);
  check(!!await waitLine(a, /Your bet is now ¥120/, 3000), 'closing tells the new amount once');
}
await wait(500);
a.lines = [];
a.chat('/casino bet 500');
check(!!await waitLine(a, /Your bet is now ¥500/, 3000), '/casino bet 500');
check(a.raw.some(l => l.startsWith('[Casino] ')), 'chat carries the casino mark');
a.lines = [];
a.chat('/casino bet 130');
check(!!await waitLine(a, /Your bet is now ¥130/, 3000), 'any amount in steps: ¥130');
a.lines = [];
a.chat('/casino bet 123');
check(!!await waitLine(a, /steps of ¥10/, 3000), 'an amount off the steps is refused');

// The same amount at another game: the slot menu shows it.
a.chat('/casino slot');
const slot = await Promise.race([new Promise(r => a.once('windowOpen', r)), wait(3000).then(() => null)]);
const text = o => JSON.stringify(o ?? '');
check(!!slot && slot.slots.some(i => i && /130/.test(text(i.customName)) && /Bet|bet/.test(text(i.customName))), 'the slot menu bets the chosen ¥130');
if (slot) a.closeWindow(slot);
// /casino: the main menu; its keno button opens keno's menu.
a.chat('/casino');
const hub = await Promise.race([new Promise(r => a.once('windowOpen', r)), wait(3000).then(() => null)]);
check(!!hub && /Lucky Casino/.test(JSON.stringify(hub.title)), '/casino opens the main menu');
if (hub) {
  await wait(300);
  const next = new Promise(r => a.once('windowOpen', r));
  await a.clickWindow(24, 0, 0);
  const keno = await Promise.race([next, wait(3000).then(() => null)]);
  check(!!keno && /Keno/.test(JSON.stringify(keno.title)), 'the keno button opens keno');
  if (keno) a.closeWindow(keno);
}
a.chat('/casino bet 10');
await wait(500);
a.quit();
console.log(failures() ? `${failures()} FAILED` : 'all passed');
process.exit(failures() ? 1 : 0);
