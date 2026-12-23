// Shared helpers for the bot checks.
import mineflayer from 'mineflayer';
import fs from 'node:fs';

const PORT = Number(process.env.PORT || 25670);
const CMDS = process.env.CMDS;
const VERSION = process.env.BOT_VERSION || '1.21.1';
export const SET_MONEY = process.env.SET_MONEY || 'ballast set {player} {amount}';
export const wait = ms => new Promise(r => setTimeout(r, ms));
export const say = c => fs.appendFileSync(CMDS, c + '\n');
let failed = 0;
export const check = (ok, what) => { console.log(`${ok ? 'ok  ' : 'FAIL'} ${what}`); if (!ok) failed++; };
export const failures = () => failed;

export const flatText = n => {
  if (n == null) return '';
  if (typeof n !== 'object') return '';
  if (n.type === 'string') return n.value;
  if (n.type === 'compound') return flatText(n.value.text) + flatText(n.value.extra);
  if (n.type === 'list') return n.value.value.map(v => flatText({ type: n.value.type, value: v })).join('');
  return Object.values(n).map(flatText).join('');
};
export const join = name => new Promise((ok, fail) => {
  const b = mineflayer.createBot({ host: '127.0.0.1', port: PORT, username: name, version: VERSION, auth: 'offline' });
  b.lines = [];
  b.raw = [];
  // Chat comes with the casino's mark ("[Casino] ") or a list bar (" ┃ "); tests match what follows it.
  b.on('message', m => { const r = m.toString(); const t = r.replace(/^\[(Casino|カジノ)\] /, '').replace(/^ ┃ /, ''); if (t.trim()) { b.raw.push(r); b.lines.push(t); console.log(`  [${name}] ${r}`); } });
  // Action bar text arrives as an NBT text component; mineflayer does not read it on 1.21.8.
  // Marked, so a result in the action bar ("Win +¥20 | Balance ...") is not taken for the one in chat.
  b._client.on('action_bar', p => { const t = flatText(p.text); b.lines.push('[bar] ' + t); console.log(`  [${name} action bar] ${t}`); });
  b._client.on('add_resource_pack', p => { b.pack = p; });
  // The chip is kept with the player across runs: start every bot on the smallest, as a new player would.
  b.once('spawn', async () => { await wait(300); b.chat('/casino bet 10'); await wait(400); b.lines = []; b.raw = []; ok(b); });
  b.once('kicked', r => fail(new Error('kicked ' + JSON.stringify(r))));
});
export const waitLine = async (b, re, ms = 5000) => {
  for (let t = 0; t < ms; t += 100) {
    const i = b.lines.findIndex(l => re.test(l));
    if (i >= 0) return b.lines.splice(0, i + 1).pop();
    await wait(100);
  }
  return null;
};
export const amount = s => Number(s.replace(/[^0-9]/g, ''));
/** A result line in chat: "Win +¥20 | ...", "Loss -¥10 | ..." or "Push | ...". */
export const RESULT_LINE = /^(Win \+¥[0-9,]+|Loss -¥[0-9,]+|Push)/;
/** What a result line did to the player's money: +20, -10 or 0. */
export const net = line => {
  const m = line.match(/^(Win|Loss) [+-](¥[0-9,]+)/);
  return m ? (m[1] === 'Win' ? 1 : -1) * amount(m[2]) : 0;
};
export const balance = async b => { await wait(300); b.lines = []; b.chat('/bal'); const l = await waitLine(b, /(Balance|所持金).*¥[0-9,]+/); return l ? amount(l.match(/¥[0-9,]+/)?.[0] ?? '') : NaN; };


/** An interaction entity's click box: mineflayer leaves width and height unset, they are in metadata 8 and 9. */
export const boxWidth = e => e.metadata?.[8] ?? 0;
export const boxHeight = e => e.metadata?.[9] ?? 0;
/** The tallest click box: a table's main part (wheel, shoe, bowl, bell). */
export const tallest = parts => parts.reduce((m, e) => (m && boxHeight(m) >= boxHeight(e) ? m : e), null);
