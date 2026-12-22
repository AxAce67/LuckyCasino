Build a casino in your world. Reels spin, a ball runs round the roulette wheel, and dealers hand out the cards. There are ten games, and you can play all of them in menus too.

Bets are in-game money. They go through Vault, so it works with economy plugins such as Ballast Economy and EssentialsX.

## Features

- Place machines and tables with `/casino place <game>`. No mods needed
- The plugin hands out a resource pack with 3D models and pictures. Players who decline it get tables built from blocks
- Results show how much money you gained or lost, for example `Win +¥3,000 | You 20, dealer 18`
- Every slot spin adds to a jackpot, which is won with three sevens
- A board in the world can show who won most this week. Big wins are announced in chat and on Discord
- Playing a lot raises your VIP rank, which gives back part of what you lost in a week
- Set daily limits on bets and losses. Players can also set their own limit or take a break
- `/casino odds` shows the return and the chance of each win. You can change the odds and payouts in the settings

## Getting started

1. Have Vault and an economy plugin installed.
2. Put `LuckyCasino.jar` in `plugins/` and start the server.
3. Open port 8174 (TCP) so players can download the pictures. If you cannot, put `luckycasino.zip` on your own web server and write its URL in `pack.url` in the settings.
4. Look at the floor and type, for example, `/casino place slot`. The machine faces you.

**Selling chips or spins for real money breaks the Minecraft EULA.**

## Games

| Game | How it plays |
|---|---|
| Slots | Right-click to spin, left-click to change the bet |
| Blackjack | Three seats at a table. Hit, stand, double and split |
| Roulette | European, with one zero. Everyone at the table bets on the same spin |
| Baccarat | Player, banker, tie and two pairs |
| Sic bo | Three dice and 52 bets, such as small, big and totals |
| Big six | A wheel with 54 segments. Pays 1 to 20 times, with two segments that pay 40 |
| Casino hold'em | You against the dealer. See three cards, then go on or fold |
| Craps | Two dice, on a long table with the same layout at both ends |
| Horse racing | Five horses run down a track on the table. Pays 2 to 7 times |
| Keno | Pick 1 to 10 of 80 numbers, and 20 are drawn |

## Commands

| Command | |
|---|---|
| `/casino` | Open the menu. Every game can be played from here |
| `/casino bet [amount]` | Set your bet, the same for every game |
| `/casino odds` | The return and the chance of each win |
| `/casino top`, `/casino stats`, `/casino vip` | Leaderboards, your record, your VIP rank |
| `/casino limit <amount>`, `/casino pause <hours>` | Your own loss limit, taking a break |
| `/casino place <game>`, `/casino remove` | Place or remove a table (admins) |
| `/casino log <player>` | See someone's latest rounds (admins) |

How to play at the tables, the odds, the permissions and the settings are in the [README](https://github.com/AxAce67/LuckyCasino#readme).

## Requirements

- Paper 1.21.8 to 26.3, or a fork such as Purpur. It does not run on Spigot or Folia
- Java 21 or newer
- Vault or VaultUnlocked, and an economy plugin
- Messages are in English and Japanese, for each player
- Sends anonymous usage statistics (server version, number of players and the like) to [bStats](https://bstats.org). To turn it off, set `enabled: false` in `plugins/bStats/config.yml`

This is a beta. If something is wrong, please report it on [GitHub](https://github.com/AxAce67/LuckyCasino/issues).
