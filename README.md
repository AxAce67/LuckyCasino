<div align="center">

<img src=".github/icon.png" width="96" height="96" alt="">

# Lucky Casino

Adds ten casino games, such as slots and roulette (Minecraft plugin, Paper / Purpur)

[![build](https://img.shields.io/github/actions/workflow/status/AxAce67/LuckyCasino/ci.yml?branch=main&label=build)](https://github.com/AxAce67/LuckyCasino/actions/workflows/ci.yml) [![release](https://img.shields.io/github/v/release/AxAce67/LuckyCasino?include_prereleases&label=release)](https://github.com/AxAce67/LuckyCasino/releases) [![license](https://img.shields.io/github/license/AxAce67/LuckyCasino)](LICENSE)<br>
![Minecraft](https://img.shields.io/badge/Minecraft-1.21.1%E2%80%9326.3-62B47A) ![server](https://img.shields.io/badge/server-Paper%20%7C%20Purpur-1E88E5) ![Java](https://img.shields.io/badge/Java-21%2B-E76F00)

**English** | [日本語](README.ja.md)

</div>

Download: [CraftShelf](https://shelf.aki.sh/en/p/lucky-casino) · [GitHub Releases](https://github.com/AxAce67/LuckyCasino/releases)

Set up a slot machine or gather around a roulette table with friends. Players can also open all ten games with `/casino` and play with their in-game balance. No client mods are required.

<img src="docs/images/roulette-en.webp" width="100%" alt="Ball circling the roulette wheel">

## Features

- Players at the track and players using the menu bet on the same horse race
- The plugin hands out a resource pack with 3D models and pictures. Players who decline it get tables built from blocks
- Results show how much money you gained or lost, for example `Win +¥3,000 | You 20, dealer 18`
- Every slot spin adds to a jackpot, which is won with three sevens
- A board in the world can show who won most this week. Big wins are announced in chat and on Discord
- Playing a lot raises your VIP rank, which gives back part of what you lost in a week
- Set daily limits on bets and losses. Players can also set their own limit or take a break
- `/casino odds` shows the return and the chance of each win. You can change the odds and payouts in the settings

## Getting started

1. Install Vault or VaultUnlocked and an economy plugin such as Ballast Economy.
2. Put `LuckyCasino.jar` in `plugins/` and start the server.
3. Open port 8174 (TCP) so players can download the pictures. If you cannot, put `luckycasino.zip` on your own web server and write its URL in `pack.url` in the settings.
4. Look at the floor and type, for example, `/casino place slot`. The machine faces you.

## Choose a game

Select a game, then expand its heading to see the controls and a short demo.

| Game | Placement command | How to play |
|---|---|---|
| [Slots](#play-slot) | `/casino place slot` | Right-click to spin, left-click to change the bet |
| [Blackjack](#play-blackjack) | `/casino place blackjack` | Three seats. Right-click to hit or left-click to stand. Double and split are also available |
| [Roulette](#play-roulette) | `/casino place roulette` | European, with one zero. Everyone at the table bets on the same spin |
| [Baccarat](#play-baccarat) | `/casino place baccarat` | Bet on Player, Banker, a tie or a pair on either side |
| [Sic bo](#play-sicbo) | `/casino place sicbo` | Three dice and 52 bets, such as small, big and totals |
| [Big six](#play-bigsix) | `/casino place bigsix` | A wheel with 54 segments. Pays 1 to 20 times, with two segments that pay 40 |
| [Casino hold'em](#play-holdem) | `/casino place holdem` | You against the dealer. See three cards, then go on or fold |
| [Craps](#play-craps) | `/casino place craps` | Two dice, on a long table with the same layout at both ends |
| [Horse racing](#play-race) | `/casino place race` | Pick the winner out of five horses. Payouts range from 2× to 7× |
| [Keno](#play-keno) | `/casino place keno` | Pick 1 to 10 of 80 numbers, and 20 are drawn |

## Playing at the tables

### Choosing your bet

One amount for every game: a chip on a layout, a slot spin, a blackjack hand, the hold'em ante. Sneak and
right-click anywhere at a table (or type `/casino bet`) and click a chip (¥100 to ¥100,000 by default), or move the amount
with the + and - buttons in steps of ¥100, ¥1,000 and ¥10,000. `/casino bet 1200` sets it directly. Left-click at
a table still steps through the chips. `chips` and `bet-step` in the config set the amounts; there is no most
per bet unless a game's `max-bet` sets one. At roulette and the other shared tables, the chip menu also
opens the betting board; at keno, the game in a menu.

### Wins and losses

Your bet leaves your money when the chip goes down. A result says how your money changed against before you bet:
bet ¥3,000 and win at 1 to 1, and ¥6,000 comes back, so the result reads `Win +¥3,000`. A loss reads `Loss -¥3,000`
(nothing more is taken), and a push gives your bet back. The figure over the table is the same.

<a id="play-slot"></a>

<details>
<summary><strong>Slots</strong> · <code>/casino place slot</code></summary>

![Reels stopping one by one](docs/images/slot-en.gif)

Left-click to select a bet and right-click to spin. Check the result and your balance above the hotbar.

</details>

<a id="play-blackjack"></a>

<details>
<summary><strong>Blackjack</strong> · <code>/casino place blackjack</code></summary>

![Dealer handing out blackjack cards](docs/images/blackjack-en.gif)

Each seat has a betting spot on the felt; the card box (the shoe) by the dealer deals.

1. Right-click an open spot to sit with your chip. Right-click your chips again to add another.
2. Right-click the card box when you're ready ("Right-click to deal" shows over it). The cards are dealt when everyone seated is ready, or when the betting time ends.
3. On your turn: right-click your spot to hit, left-click to stand, or use the buttons in chat (hit, stand, double, split).
4. If you leave or wait too long, you stand. Before the deal, left-click your spot to leave with your bet back.

</details>

<a id="play-roulette"></a>

<details>
<summary><strong>Roulette</strong> · <code>/casino place roulette</code></summary>

![Ball circling the roulette wheel](docs/images/roulette-en.gif)

1. Right-click a place on the layout to put a chip there; left-click to take your chips off it.
2. Left-click the wheel to change your chip, right-click it to see the whole layout as a menu (bets made there count too).
3. The wheel spins 20 seconds after the first chip goes down, or as soon as everyone betting right-clicks it. Winners are paid when the ball drops.

</details>

<a id="play-baccarat"></a>

<details>
<summary><strong>Baccarat</strong> · <code>/casino place baccarat</code></summary>

![Cards dealt to Player and Banker](docs/images/baccarat-en.gif)

Right-click a spot to bet and left-click it to take back your chips. Left-click the card shoe to change your chip size. Before placing a bet, you can right-click the card shoe to open the layout in a menu.

The round starts when the timer runs out or everyone who placed a bet right-clicks the card shoe. Move more than five blocks away before the round starts to get your chips back.

</details>

<a id="play-sicbo"></a>

<details>
<summary><strong>Sic bo</strong> · <code>/casino place sicbo</code></summary>

![Shaker with three dice](docs/images/sicbo-en.gif)

Right-click a spot to bet and left-click it to take back your chips. Left-click the shaker to change your chip size. Before placing a bet, you can right-click the shaker to open the layout in a menu.

The round starts when the timer runs out or everyone who placed a bet right-clicks the shaker. Move more than five blocks away before the round starts to get your chips back.

</details>

<a id="play-bigsix"></a>

<details>
<summary><strong>Big six</strong> · <code>/casino place bigsix</code></summary>

![Spinning wheel with 54 segments](docs/images/bigsix-en.gif)

Right-click a spot to bet and left-click it to take back your chips. Left-click the wheel to change your chip size. Before placing a bet, you can right-click the wheel to open the layout in a menu.

The round starts when the timer runs out or everyone who placed a bet right-clicks the wheel. Move more than five blocks away before the round starts to get your chips back.

</details>

<a id="play-holdem"></a>

<details>
<summary><strong>Casino hold'em</strong> · <code>/casino place holdem</code></summary>

![A hand of casino hold’em against the dealer](docs/images/holdem-en.gif)

One player at a time plays against the dealer.

1. Right-click ANTE to put a chip down, again for more; left-click it to take the ante back.
2. Press DEAL (or wait for the timer) to deal.
3. After the flop, right-click CALL to bet twice the ante and see the turn and river, or right-click ANTE to fold.
4. Waiting too long or walking away folds. If the server stops the hand, the ante comes back.

</details>

<a id="play-craps"></a>

<details>
<summary><strong>Craps</strong> · <code>/casino place craps</code></summary>

![Dice rolling across the craps table](docs/images/craps-en.gif)

Craps works like baccarat: right-click the layout to bet and the dice bowl to roll. Both ends of the table have
the same layout; your chips show at the end you bet at.

- Pass and don't pass go down on the come-out roll (the pucks say OFF); come and don't come once the point is on.
  A come bet moves into the box of the next number rolled.
- With the point on, right-click your pass or don't pass bet again to take odds behind it: up to 3, 4 or 5 times
  the line bet on 4 and 10, 5 and 9, 6 and 8 (6 times on don't pass). Odds pay true odds.
- Pass and come bets with a point can't be taken back; the others can. Bets left on the layout ride the next
  roll, and walking away leaves them to play out. Place bets are off on the come-out roll.

</details>

<a id="play-race"></a>

<details>
<summary><strong>Horse racing</strong> · <code>/casino place race</code></summary>

![Five horses racing across the tabletop](docs/images/race-en.gif)

Everyone bets on the same race. Put chips on a horse, then ring the bell or wait. The menu shows the same race.

</details>

<a id="play-keno"></a>

<details>
<summary><strong>Keno</strong> · <code>/casino place keno</code></summary>

![Drawn numbers lighting up on the keno board](docs/images/keno-en.gif)

Play at the keno stand (`/casino place keno`) or in the menu (`/casino keno`). At the stand:

1. Click numbers on the board to pick them. Only you see your picks.
2. Set the bet with BET: right-click for more, left-click for less.
3. Press DRAW. 20 numbers are drawn and light up on the board. Your hits turn gold.

To have numbers picked for you, right-click QUICK PICK. Left-click it to change how many, from 1 to 10. CLEAR starts over.

</details>

## Commands and permissions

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

## Configuration

Reels, payouts, rules, bets and more are in `plugins/LuckyCasino/config.yml`. Run `/casino reload` after a change. The ones people change most:

| Key | Meaning |
|---|---|
| `language` | Language of what everyone sees at once: signs at the tables, boards, Discord. `auto` (the server's), `en` or `ja` |
| `slot.progressive` | Share of each bet that goes into the jackpot, and the amount it starts from |
| `limits.daily-bet`, `limits.daily-loss` | How much one player can bet and lose in a day. `0` for no limit |
| `limits.self` | `false` turns off `/casino limit` and `/casino pause` |
| `vip.ranks` | The VIP ranks, from the smallest total bet up |
| `announce.min-win`, `announce.multiplier` | How big a win everyone hears about |
| `announce.discord-webhook` | Discord webhook URL for big wins, jackpots and new VIP ranks |
| `log.enabled`, `log.keep-days` | Whether to keep a record of rounds, and for how many days. It is in `plugins/LuckyCasino/logs/<date>.csv` |

- Hitting the jackpot with a bet of the biggest chip or more wins all of it. A smaller bet wins a share to match.
- A VIP rank's `rebate` is the share of a week's net loss that is given back the week after. Ranks are never lost.
- If a payout needs review, check `vip-pending` for that player in `stats.yml` against the economy ledger. The entry records the week and amount. No automatic retry occurs. Back up the file and stop the server before any manual reconciliation.
- Only finished rounds count towards the daily limits. Refunds do not.

### Boards

Both are four blocks wide.

- `/casino place top`: the leaderboard. Right-click for this week in chat, left-click for the biggest wins.
- `/casino place vip`: VIP. The biggest bettors, and for each rank what it takes, what it gives back and how many have it.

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

## Resource pack

The plugin builds `plugins/LuckyCasino/luckycasino.zip` from `plugins/LuckyCasino/pack/` and hands it out on join.

- Pictures are drawn over plain items (sweet berries, gold ingot and so on) by their custom_model_data, so
  your other packs stay as they are, unless they change those same items.
- Change the pictures by replacing the PNGs in `plugins/LuckyCasino/pack/assets/luckycasino/textures/item/`, then `/casino reload`.
- Behind Velocity or BungeeCord, or to use your own web server, upload `luckycasino.zip` and set `pack.url`.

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

## Requirements

- Paper 1.21.1 to 26.3, or a fork such as Purpur. It does not run on Spigot or Folia
- Java 21 or newer
- Vault or VaultUnlocked, and an economy plugin
- Messages are in English and Japanese, for each player
- Sends anonymous usage statistics (server version, number of players and the like) to [bStats](https://bstats.org). To turn it off, set `enabled: false` in `plugins/bStats/config.yml`
- Asks [CraftShelf](https://shelf.aki.sh) twice a day whether a new version is out. It sends only the versions of this plugin and of Minecraft. To turn it off, set `update-check: false` in `config.yml`

For in-game use only. Do not charge real money or convertible currency for plays, or let players cash out chips or winnings.

## Building

```sh
./gradlew build
```

The jar is `paper/build/libs/LuckyCasino-<version>.jar`. `e2e/` holds the bot tests; CI runs them all on a fresh
Paper server (`e2e/ci.sh`).

## License

[MIT](LICENSE)
