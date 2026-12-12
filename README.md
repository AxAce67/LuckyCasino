<div align="center">

<img src=".github/icon.png" width="96" height="96" alt="">

# Lucky Casino

Casino games for Minecraft servers (Paper / Purpur): slots, blackjack, roulette, baccarat, sic bo, big six, casino hold'em, craps, horse racing and keno, on tables in the world and in menus

[![build](https://img.shields.io/github/actions/workflow/status/AxAce67/LuckyCasino/ci.yml?branch=main&label=build)](https://github.com/AxAce67/LuckyCasino/actions/workflows/ci.yml) [![release](https://img.shields.io/github/v/release/AxAce67/LuckyCasino?include_prereleases&label=release)](https://github.com/AxAce67/LuckyCasino/releases) [![modrinth](https://img.shields.io/badge/Modrinth-lucky--casino--plugin-00AF5C)](https://modrinth.com/plugin/lucky-casino-plugin) [![license](https://img.shields.io/github/license/AxAce67/LuckyCasino)](LICENSE)<br>
![Minecraft](https://img.shields.io/badge/Minecraft-1.21.8%E2%80%9326.3-62B47A) ![server](https://img.shields.io/badge/server-Paper%20%7C%20Purpur-1E88E5) ![Java](https://img.shields.io/badge/Java-21%2B-E76F00)

**English** | [日本語](README.ja.md)

</div>

Download: [Modrinth](https://modrinth.com/plugin/lucky-casino-plugin) or [GitHub Releases](https://github.com/AxAce67/LuckyCasino/releases)

Slot machines, card tables, roulette and money wheels that stand in your world, with spinning reels, cards dealt
from the shoe, a ball that runs round the wheel, dice in a shaker and dealers who watch you play, and the same games
in chest menus.
Bets and wins go through your economy plugin (Vault), so it works with Ballast Economy, EssentialsX and others.

- **Slots**: right-click a machine to spin, left-click to change the bet
- **Blackjack**: three seats per table, hit, stand, double and split, the dealer stands on soft 17 and blackjack pays 3:2 (all in the config)
- **Roulette**: European wheel (one zero), straight-up numbers and the outside bets, everyone at the table bets on the same spin
- **Baccarat**: player, banker (pays 0.95 to 1), tie and the two pairs, with the usual third-card rules
- **Sic bo**: three dice, Macau pays, all 52 bets (small and big, totals, doubles, triples, pairs of numbers, singles)
- **Big six**: a 54-segment money wheel with a clapper; 1, 2, 5, 10 and 20 to 1, and 40 to 1 for the joker and the logo
- **Casino hold'em**: you against the dealer. Ante, see the flop, then call (twice the ante) or fold; the dealer needs a pair of 4s
- **Craps**: a long table with the same layout at both ends. Pass and don't pass, come and don't come, odds behind the line at true odds (3-4-5x), the field, place bets, big 6 and 8, hardways and one-roll bets
- **Horse racing**: five horses at 2, 3, 4, 5 and 7 to 1 run down a track on the table
- **Keno**: mark 1 to 10 of 80 numbers, 20 are drawn, in a keno lounge: a big board of the 80 numbers, a desk and a ball blower
- **Progressive jackpot**: 1% of every slot bet goes into a shared pool, won with three sevens and shown above the machines
- **Leaderboards**: this week's biggest winners and the biggest wins, on a lit board in the world with the top three's heads, and with `/casino top`
- **Player records**: `/casino stats` shows this week, all time and each game: rounds, win rate, net and best win
- **VIP ranks**: earned by the total bet; each rank gives back a share of a week's net loss the week after, taken with `/casino vip`
- **Big wins told to everyone**: in chat, and on Discord through a webhook, with jackpots and new VIP ranks
- **Play log**: every round in a CSV file per day; admins look a player up with `/casino log <player>`
- **Limits**: daily bet and loss caps for the server, and players can set their own loss limit or take a break
- **PlaceholderAPI**: the jackpot, a player's results and the leaderboards for scoreboards and holograms
- **Menus**: `/casino` opens the main menu: every game, your bet, record, leaderboards, VIP, odds and limits. `/casino <game>` opens a game straight away
- **Short, clear chat**: every result starts with the win or loss and what it did to your money (`Win +¥3,000 | You 20, dealer 18`); the action bar shows your money after. How-to hints show once, then on hover
- **Result boards**: roulette, baccarat and sic bo show their last results over the table, newest first
- **No mods needed**: the tables are built from display entities
- **Pictures and models**: a resource pack handed out by the plugin itself, with 3D models of the slot machine, the dealer and the wheel, and a printed felt. Players who decline it still play and see tables built from blocks
- **Fair and open**: the result is decided when you spin; `/casino odds` shows the exact return and the chance of each pay
- **Yours to change**: reels, pays, bets and pictures are all in the config
- **Safe with money**: the bet is taken first and the win paid at the end; leaving or a restart mid-spin pays at once
- English and Japanese, per player

In-game money only. Selling chips or spins for real money breaks the Minecraft EULA.

## Requirements

- Paper 1.21.8 or newer, or a fork such as Purpur. In CI, bots play every game on Paper 1.21.8 and 26.1.2, and the plugin is started on Paper 26.3 and 26.4 and Purpur 1.21.8 and 26.3. Spigot and Folia are not supported.
- Java 21 or newer
- Vault or VaultUnlocked, and an economy plugin

## Getting started

1. Put `LuckyCasino.jar` in `plugins/` and start the server.
2. Open port 8174 (TCP) so players can download the pictures, or set `pack.url` (see below).
3. Look at the floor and run `/casino place <game>` (`slot`, `blackjack`, `roulette`, `baccarat`, `sicbo`, `bigsix`, `holdem`, `craps`, `race`, `keno`, `top` or `vip`). It faces you.

## Commands

| Command | What it does | Permission |
|---|---|---|
| `/casino` | The main menu | `luckycasino.menu` |
| `/casino slot` | Slots in a menu | `luckycasino.menu` |
| `/casino blackjack` | Blackjack in a menu | `luckycasino.menu` |
| `/casino roulette` | Roulette in a menu, on your own | `luckycasino.menu` |
| `/casino baccarat`, `sicbo`, `bigsix`, `holdem`, `craps`, `race`, `keno` | The other games in a menu | `luckycasino.menu` |
| `/casino bet [amount]` | Pick the amount you bet, the same at every game (no amount: the chip menu) | `luckycasino.play` |
| `/casino odds` | Return, chance of each pay, and the totals so far | `luckycasino.play` |
| `/casino top [week\|all\|best]` | Leaderboards | `luckycasino.play` |
| `/casino stats [player]` | Your record: this week, all time, VIP rank and each game (`me` works too). Another player's needs `luckycasino.stats.others` | `luckycasino.play` |
| `/casino vip [claim]` | Your VIP rank, the way to the next, and the rebate waiting; `claim` takes it | `luckycasino.play` |
| `/casino limit <amount\|off>` | Your own daily loss limit; lowering it applies now, raising it tomorrow | `luckycasino.play` |
| `/casino pause <hours>` | No betting for a while; can't be undone | `luckycasino.play` |
| `/casino place <game>` | Put a machine or table on the block you look at | `luckycasino.admin` |
| `/casino remove` | Remove the machine or table you look at | `luckycasino.admin` |
| `/casino log <player> [count]` | A player's latest rounds from the play log (last 14 days) | `luckycasino.admin` |
| `/casino reload` | Read config.yml again | `luckycasino.admin` |

`luckycasino.play` (default: everyone) lets players use the machines and tables.

## Odds

With the default reels the slots return 95.8% of bets and 18.1% of spins win something. The jackpot
(three sevens, 250 times the bet) comes 1 in 9,680 spins. Change `slot.reels` and `slot.pays` in
`config.yml`, then `/casino odds` shows the new figures; they are counted over every way the reels can stop.

Blackjack with the default rules (six decks, dealer stands on soft 17, blackjack pays 3:2, double after
split) has a house edge of about 0.4% against a player who plays perfectly. `/casino odds` measures it for your
rules.

Every roulette bet returns 36 for every 37 staked: the house keeps 2.7%, whatever you bet on.

| Game | House edge |
|---|---|
| Baccarat (8 decks) | banker 1.06%, player 1.24%, tie 14.4%, pairs 10.4% |
| Sic bo | small and big 2.78%, the other bets 7.9% to 19% |
| Big six | 1: 11.1%, 2: 16.7%, 5: 22.2%, 10: 18.5%, 20: 22.2%, joker and logo 24.1% |
| Casino hold'em | about 2.2% of the ante |
| Craps | pass and come 1.41%, don't pass and don't come 1.36%, odds 0%, field 2.78%, place 6 and 8 1.52%, 5 and 9 4.00%, 4 and 10 6.67%, big 6 and 8 9.09%, hardways 9.09% to 11.1%, one-roll bets 11.1% to 16.7% |
| Horse racing | 7.0% on every horse |
| Keno | about 10% to 12%, depending on how many numbers you mark |

The progressive jackpot adds to the slots' return: what goes into the pool comes back out to whoever wins it.

## Jackpot, leaderboards, VIP and limits

- `slot.progressive` sets the share of each bet that goes into the pool and the amount it starts from. A max bet wins the whole pool; smaller bets win their share of it.
- `/casino place top` puts up a leaderboard, four blocks wide. Right-click it for this week in chat, left-click for the biggest wins.
- `/casino place vip` puts up a VIP board of the same size: the biggest bettors in their rank's colour, and each rank with what it takes, what it gives back and how many hold it.
- `language` sets the language of what everyone sees at once (signs at the tables, the boards, Discord): `auto` (the server's), `en` or `ja`.
- `vip.ranks` lists the ranks from the smallest total bet up, each with its `rebate`: the share of a week's net loss (wins taken off) given back the week after. Ranks are never lost.
- `announce.min-win` and `announce.multiplier` decide which wins everyone hears about. Put a Discord webhook URL in `announce.discord-webhook` to post them, jackpots and new VIP ranks to a channel.
- `log` writes every round, rebate and table change to `plugins/LuckyCasino/logs/<date>.csv` and keeps `keep-days` of them.
- `limits.daily-bet` and `limits.daily-loss` cap every player (0: no cap). Only settled rounds count, so refunds never do. Set `limits.self: false` to turn off `/casino limit` and `/casino pause`.

## PlaceholderAPI

With PlaceholderAPI installed, these work anywhere it does. Add `_raw` for a plain number.

| Placeholder | Value |
|---|---|
| `%luckycasino_jackpot%` | The jackpot pool |
| `%luckycasino_week_net%`, `%luckycasino_all_net%` | The player's wins minus bets, this week or ever |
| `%luckycasino_best%` | The player's biggest single win |
| `%luckycasino_plays%`, `%luckycasino_week_plays%` | Rounds played |
| `%luckycasino_today_bet%`, `%luckycasino_today_lost%`, `%luckycasino_limit%` | Today's bets and losses, and the player's limit |
| `%luckycasino_top_<week\|all\|best>_<1-10>_<name\|amount>%` | The leaderboards |
| `%luckycasino_vip%`, `%luckycasino_vip_plain%`, `%luckycasino_vip_id%` | The player's VIP rank, coloured, plain, or its id |
| `%luckycasino_vip_next%`, `%luckycasino_rebate%` | Left to bet for the next rank, and the rebate waiting |

## The resource pack

The plugin builds `plugins/LuckyCasino/luckycasino.zip` from `plugins/LuckyCasino/pack/` and hands it out on join.

- Pictures are drawn over plain items (sweet berries, gold ingot and so on) by their custom_model_data, so
  your other packs stay as they are, unless they change those same items.
- Change the pictures by replacing the PNGs in `plugins/LuckyCasino/pack/assets/luckycasino/textures/item/`, then `/casino reload`.
- Behind Velocity or BungeeCord, or to use your own web server, upload `luckycasino.zip` and set `pack.url`.

## Wins and losses

Your bet leaves your money when the chip goes down. A result says how your money changed against before you bet:
bet ¥3,000 and win at 1 to 1, and ¥6,000 comes back, so the result reads `Win +¥3,000`. A loss reads `Loss -¥3,000`
(nothing more is taken), and a push gives your bet back. The figure over the table is the same.

## Choosing your bet

One amount for every game: a chip on a layout, a slot spin, a blackjack hand, the hold'em ante. Sneak and
right-click anywhere at a table (or type `/casino bet`) and click a chip (¥100 to ¥100,000 by default), or move the amount
with the + and - buttons in steps of ¥100, ¥1,000 and ¥10,000. `/casino bet 1200` sets it directly. Left-click at
a table still steps through the chips. `chips` and `bet-step` in the config set the amounts; there is no most
per bet unless a game's `max-bet` sets one. At roulette and the other shared tables, the chip menu also
opens the betting board; at keno, the game in a menu.

## Blackjack at a table

Each seat has a betting spot on the felt; the card box (the shoe) by the dealer deals.

1. Right-click an open spot to sit with your chip. Right-click your chips again to add another.
2. Right-click the card box when you're ready ("Right-click to deal" shows over it). The cards are dealt when everyone seated is ready, or when the betting time ends.
3. On your turn: right-click your spot to hit, left-click to stand, or use the buttons in chat (hit, stand, double, split).
4. If you leave or wait too long, you stand. Before the deal, left-click your spot to leave with your bet back.

## Roulette at a table

1. Right-click a place on the layout to put a chip there; left-click to take your chips off it.
2. Left-click the wheel to change your chip, right-click it to see the whole layout as a menu (bets made there count too).
3. The wheel spins 20 seconds after the first chip goes down, or as soon as everyone betting right-clicks it. Winners are paid when the ball drops.

## Baccarat, sic bo and big six at a table

These work like roulette: everyone at the table bets on the same coup, roll or spin.

1. Right-click a place on the layout to put a chip there; left-click to take your chips off it.
2. Left-click the shoe, the shaker or the wheel to change your chip; right-click it with no bet down for the whole layout as a menu.
3. The round starts when the betting time runs out, or as soon as everyone betting right-clicks the shoe, shaker or wheel.
4. Walk more than five blocks away before then and your chips come back.

## Craps at a table

Craps works like baccarat: right-click the layout to bet and the dice bowl to roll. Both ends of the table have
the same layout; your chips show at the end you bet at.

- Pass and don't pass go down on the come-out roll (the pucks say OFF); come and don't come once the point is on.
  A come bet moves into the box of the next number rolled.
- With the point on, right-click your pass or don't pass bet again to take odds behind it: up to 3, 4 or 5 times
  the line bet on 4 and 10, 5 and 9, 6 and 8 (6 times on don't pass). Odds pay true odds.
- Pass and come bets with a point can't be taken back; the others can. Bets left on the layout ride the next
  roll, and walking away leaves them to play out. Place bets are off on the come-out roll.

## Horse racing and keno

Horse racing is a shared table too: put chips on a horse, then ring the bell or wait. The menu shows the same race.
Keno is played in a keno lounge (`/casino place keno`) or with `/casino keno`. At the lounge, click numbers on the
board to mark them (only you see your marks), set the bet (right-click BET for more, left-click for less), use QUICK
PICK (right-click picks that many numbers for you, left-click changes how many: 1 to 10) or CLEAR, and press DRAW. The blower tumbles its balls, the 20 drawn roll out onto the rack and light up on the
board; your hits turn gold. The chip menu (sneak + right-click) opens the same game in a menu.

## Casino hold'em at a table

One player at a time plays against the dealer.

1. Right-click ANTE to put a chip down, again for more; left-click it to take the ante back.
2. Press DEAL (or wait for the timer) to deal.
3. After the flop, right-click CALL to bet twice the ante and see the turn and river, or right-click ANTE to fold.
4. Waiting too long or walking away folds. If the server stops the hand, the ante comes back.

## Building

```sh
./gradlew build
```

The jar is `paper/build/libs/LuckyCasino-<version>.jar`. `e2e/` holds the bot tests; CI runs them all on a fresh
Paper server (`e2e/ci.sh`).

## License

MIT
