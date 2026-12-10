<div align="center">

# Lucky Casino

Casino games for Minecraft servers (Paper / Purpur): slots, blackjack and roulette, on tables in the world and in menus

[![build](https://img.shields.io/github/actions/workflow/status/AxAce67/LuckyCasino/ci.yml?branch=main&label=build)](https://github.com/AxAce67/LuckyCasino/actions/workflows/ci.yml) [![license](https://img.shields.io/github/license/AxAce67/LuckyCasino)](LICENSE)<br>
![Minecraft](https://img.shields.io/badge/Minecraft-1.21.8%2B-62B47A) ![server](https://img.shields.io/badge/server-Paper%20%7C%20Purpur-1E88E5) ![Java](https://img.shields.io/badge/Java-21%2B-E76F00)

**English** | [日本語](README.ja.md)

</div>

Slot machines, blackjack tables and roulette wheels that stand in your world, with spinning reels, cards dealt
from the shoe, a ball that runs round the wheel and dealers who watch you play, and the same games in chest menus.
Bets and wins go through your economy plugin (Vault), so it works with Ballast Economy, EssentialsX and others.

- **Slots**: right-click a machine to spin, left-click to change the bet
- **Blackjack**: three seats per table, hit, stand, double and split, the dealer stands on soft 17 and blackjack pays 3:2 (all in the config)
- **Roulette**: European wheel (one zero), straight-up numbers and the outside bets, everyone at the table bets on the same spin
- **Menus**: `/casino slot`, `/casino blackjack` and `/casino roulette` open the same games in a chest menu
- **No mods needed**: the tables are built from display entities
- **Pictures and models**: a resource pack handed out by the plugin itself, with 3D models of the slot machine, the dealer and the wheel, and a printed felt. Players who decline it still play and see tables built from blocks
- **Fair and open**: the result is decided when you spin; `/casino odds` shows the exact return and the chance of each pay
- **Yours to change**: reels, pays, bets and pictures are all in the config
- **Safe with money**: the bet is taken first and the win paid at the end; leaving or a restart mid-spin pays at once
- English and Japanese, per player

In-game money only. Selling chips or spins for real money breaks the Minecraft EULA.

## Requirements

- Paper 1.21.8 or newer, or a fork such as Purpur. Tested with bots on 1.21.8. Spigot and Folia are not supported.
- Java 21 or newer
- Vault or VaultUnlocked, and an economy plugin

## Getting started

1. Put `LuckyCasino.jar` in `plugins/` and start the server.
2. Open port 8174 (TCP) so players can download the pictures, or set `pack.url` (see below).
3. Look at the floor and run `/casino place slot`, `/casino place blackjack` or `/casino place roulette`. It faces you.

## Commands

| Command | What it does | Permission |
|---|---|---|
| `/casino slot` | Slots in a menu | `luckycasino.menu` |
| `/casino blackjack` | Blackjack in a menu | `luckycasino.menu` |
| `/casino roulette` | Roulette in a menu, on your own | `luckycasino.menu` |
| `/casino odds` | Return, chance of each pay, and the totals so far | `luckycasino.play` |
| `/casino place <slot\|blackjack\|roulette>` | Put a machine or table on the block you look at | `luckycasino.admin` |
| `/casino remove` | Remove the machine or table you look at | `luckycasino.admin` |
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

## The resource pack

The plugin builds `plugins/LuckyCasino/luckycasino.zip` from `plugins/LuckyCasino/pack/` and hands it out on join.

- Pictures are drawn over plain items (sweet berries, gold ingot and so on) by their custom_model_data, so
  your other packs stay as they are, unless they change those same items.
- Change the pictures by replacing the PNGs in `plugins/LuckyCasino/pack/assets/luckycasino/textures/item/`, then `/casino reload`.
- Behind Velocity or BungeeCord, or to use your own web server, upload `luckycasino.zip` and set `pack.url`.

## Blackjack at a table

Each seat has a betting circle on the felt; you click the circle.

1. Right-click a circle to sit with your bet (left-click it first to change the bet).
2. The cards are dealt when the betting time ends, or when everyone seated right-clicks their circle again.
3. On your turn: right-click your circle to hit, left-click to stand, or use the buttons in chat (hit, stand, double, split).
4. If you leave or wait too long, you stand. Before the deal, left-click your circle to leave with your bet back.

## Roulette at a table

1. Right-click a place on the layout to put a chip there; left-click to take your chips off it.
2. Left-click the wheel to change your chip, right-click it to see the whole layout as a menu (bets made there count too).
3. The wheel spins 20 seconds after the first chip goes down. Winners are paid when the ball drops.

## Building

```sh
./gradlew build
```

The jar is `paper/build/libs/LuckyCasino-<version>.jar`. `e2e/` holds the bot test.

## License

MIT
