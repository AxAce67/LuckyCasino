Build a casino in your world. Reels spin, a ball runs round the roulette wheel, and dealers hand out the cards. There are ten games, and you can play all of them in menus too.

Bets are in-game money. They go through Vault, so it works with economy plugins such as Ballast Economy and EssentialsX.

## Games

### Slots

![Slots](https://shelf.aki.sh/media/63a37740da01ca2a335455e96c4cf6ee025f4f418a3f214368817c6e2cca4696)

Right-click a slot machine to spin, left-click to change the bet. Every spin adds to a jackpot, which is won with three sevens.

### Keno

![Keno](https://shelf.aki.sh/media/c29c7d3f5625681627b6069dbe49393b21b43cf00a6add012a7443ea1e994ee0)

In keno you pick 1 to 10 of 80 numbers. 20 are drawn, and the payout depends on how many you hit.

### Card games

![Blackjack](https://shelf.aki.sh/media/00d739e485726be34bf3edd76f38bffcc5a13e468d27dee70214b5179588ca35)

| Game | How it plays |
|---|---|
| Blackjack | Three seats at a table. Hit, stand, double and split |
| Baccarat | Player, banker, tie and two pairs |
| Casino hold'em | You against the dealer. See three cards, then go on or fold |

### Games with a betting layout

Right-click the spot on the layout that you want to bet on.

![Craps](https://shelf.aki.sh/media/588370bb9736b753bba3ed3eccb5eefcad130d1c54be4063345026ce30d35b7b)

![Big Six](https://shelf.aki.sh/media/61131c1cde5a7200ea546d590a12f0788137b404868f9cdfdc4e7246f2bb6eba)

| Game | How it plays |
|---|---|
| Roulette | European, with one zero. Everyone at the table bets on the same spin |
| Craps | Two dice, on a long table with the same layout at both ends |
| Sic bo | Three dice and 52 bets, such as small, big and totals |
| Big six | A wheel with 54 segments. Pays 1 to 20 times, with two segments that pay 40 |
| Horse racing | Five horses run down a track on the table. Pays 2 to 7 times |

## Features

### Machines and tables

- Place them with `/casino place <game>`. No mods needed
- A resource pack brings the 3D models and pictures. Players who decline it get tables built from blocks
- Results show how much money you gained or lost

### Rankings and rewards

- A board in the world can show who won most this week
- Big wins are announced in chat and on Discord
- Playing a lot raises your VIP rank, which gives back part of what you lost in a week

### Limits

- Set daily limits on bets and losses
- Players can also set their own limit or take a break

### Odds

- `/casino odds` shows the return and the chance of each win
- You can change the odds and payouts in the settings

## Getting started

1. Have Vault and an economy plugin installed.
2. Put `LuckyCasino.jar` in `plugins/` and start the server.
3. Open port 8174 (TCP) so players can download the pictures. If you cannot, put `luckycasino.zip` on your own web server and write its URL in `pack.url` in the settings.
4. Look at the floor and type, for example, `/casino place slot`. The machine faces you.

**Selling chips or spins for real money breaks the Minecraft EULA.**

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

## Troubleshooting

### It says no economy plugin was found

Vault alone is not enough. You also need a plugin that handles money, such as Ballast Economy or EssentialsX. Install both and restart the server.

### The machines look like plain blocks and items

The resource pack has not reached the player. Check these in order.

- Did the player decline the resource pack when joining? They can choose the server on the multiplayer screen, press Edit and enable resource packs
- Can port 8174 (TCP) be reached from outside?
- Are you using Velocity or BungeeCord? If so, put `luckycasino.zip` on your own web server and write its URL in `pack.url`

### It says a limit has been reached

If it is the limit the player set, `/casino limit` shows it. Otherwise it is the server's `limits.daily-bet` or `limits.daily-loss`. Both count one day, so betting opens again when the date changes.

### What happens to a bet when someone leaves the server

The round goes on to the end, and winnings are added to their balance. Admins can check the result with `/casino log <player>`.

## Requirements

- Paper 1.21.1 to 26.3, or a fork such as Purpur. It does not run on Spigot or Folia
- Java 21 or newer
- Vault or VaultUnlocked, and an economy plugin
- Messages are in English and Japanese, for each player

### Connections to other sites

- Sends anonymous usage statistics (server version, number of players and the like) to [bStats](https://bstats.org). To turn it off, set `enabled: false` in `plugins/bStats/config.yml`
- Asks [CraftShelf](https://shelf.aki.sh) twice a day whether a new version is out. It sends only the versions of this plugin and of Minecraft. To turn it off, set `update-check: false` in `config.yml`

This is a beta. If something is wrong, please report it on [GitHub](https://github.com/AxAce67/LuckyCasino/issues).
