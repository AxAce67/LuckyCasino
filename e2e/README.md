# End-to-end tests

Bots (mineflayer) join a real Paper server and play every game: menus and tables in the world, the money after
each round, the jackpot, leaderboards, VIP, limits and PlaceholderAPI. CI runs them all on each push.

## The whole run, as CI does

```sh
./gradlew build
(cd e2e && npm ci)
e2e/ci.sh /path/to/BallastEconomy-Paper.jar          # E2E_TESTS="chips slots" for only some
```

`ci.sh` downloads Paper 1.21.1, Vault and PlaceholderAPI into `run/e2e/` (checksums verified), starts the server on
port 25670 with small test chips and English, runs each test and checks the server log for errors.

## One test on your own server

The server needs Paper 1.21.1, Vault, Ballast Economy and Lucky Casino, `online-mode=false`, port 25670, and must
read console commands from a file (`tail -f cmds | java -jar paper.jar --nogui`). Set `chips: [10, 50, 100, 500, 1000]`
and `bet-step: 10` in the config.

```sh
CMDS=/path/to/server/cmds SERVER=/path/to/server node slots.mjs
```

| Test | What it plays |
|---|---|
| `chips.mjs` | The chip menu, `/casino bet` and the main menu |
| `slots.mjs`, `jackpot.mjs` | Slots in the menu and on a machine, the progressive jackpot |
| `blackjack.mjs`, `roulette.mjs` | Those games in the menu and at a table |
| `tables.mjs` | Baccarat, sic bo, big six and casino hold'em |
| `craps.mjs`, `race.mjs`, `keno.mjs` | The other games |
| `ranking.mjs`, `records.mjs` | Leaderboards, the VIP board, records and VIP ranks |
| `limits.mjs` | Daily limits, a player's own limit and a break |
| `placeholders.mjs` | PlaceholderAPI (needs PlaceholderAPI) |

The bots give themselves money with `ballast set`. For another economy plugin, set `SET_MONEY`, for example
`SET_MONEY='eco set {player} {amount}'`.
