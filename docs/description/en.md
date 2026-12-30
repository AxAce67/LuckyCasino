Set up a slot machine or gather around a roulette table with friends. Players can also open all ten games with `/casino` and play with their in-game balance. No client mods are required.

## At the tables

### Horse racing

![Five horses racing across the tabletop](../images/race-en.gif)

Place a chip on your horse’s square and ring the bell to start the race. The five horses run across the tabletop. Players in the menu bet on the same race.

### Roulette

![Ball circling the roulette wheel](../images/roulette-en.gif)

Right-click a number or color to put down a chip. Once everyone who placed a bet right-clicks the wheel, it spins without waiting for the timer.

### Blackjack

![Dealer handing out blackjack cards](../images/blackjack-en.gif)

Choose an empty seat and right-click the card shoe beside the dealer when you’re ready. On your turn, right-click your spot for another card or left-click to stand.

## Place any of the ten games

Aim at the floor where you want the game to go and run its command.

| Game | Placement command | How to play |
|---|---|---|
| Slots | `/casino place slot` | Right-click to spin, left-click to change the bet |
| Blackjack | `/casino place blackjack` | Three seats. Right-click to hit or left-click to stand. Double and split are also available |
| Roulette | `/casino place roulette` | European, with one zero. Everyone at the table bets on the same spin |
| Baccarat | `/casino place baccarat` | Bet on Player, Banker, a tie or a pair on either side |
| Sic bo | `/casino place sicbo` | Three dice and 52 bets, such as small, big and totals |
| Big six | `/casino place bigsix` | A wheel with 54 segments. Pays 1 to 20 times, with two segments that pay 40 |
| Casino hold'em | `/casino place holdem` | You against the dealer. See three cards, then go on or fold |
| Craps | `/casino place craps` | Two dice, on a long table with the same layout at both ends |
| Horse racing | `/casino place race` | Pick the winner out of five horses. Payouts range from 2× to 7× |
| Keno | `/casino place keno` | Pick 1 to 10 of 80 numbers, and 20 are drawn |

## Features

### Machines and tables

- Each spin adds to the jackpot. Three sevens win it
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

1. Install Vault or VaultUnlocked and an economy plugin such as Ballast Economy.
2. Put `LuckyCasino.jar` in `plugins/` and start the server.
3. Open port 8174 (TCP) so players can download the pictures. If you cannot, put `luckycasino.zip` on your own web server and write its URL in `pack.url` in the settings.
4. Look at the floor and type, for example, `/casino place slot`. The machine faces you.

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

For in-game use only. Do not charge real money or convertible currency for plays, or let players cash out chips or winnings.

### Connections to other sites

- Sends anonymous usage statistics (server version, number of players and the like) to [bStats](https://bstats.org). To turn it off, set `enabled: false` in `plugins/bStats/config.yml`
- Asks [CraftShelf](https://shelf.aki.sh) twice a day whether a new version is out. It sends only the versions of this plugin and of Minecraft. To turn it off, set `update-check: false` in `config.yml`

This is a beta. If something is wrong, please report it on [GitHub](https://github.com/AxAce67/LuckyCasino/issues).
