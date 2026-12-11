# End-to-end check

`slots.mjs` plays the slots with two bots on a running test server: the menu, a machine in the world, the
money and the resource pack.
`blackjack.mjs` and `roulette.mjs` do the same for those tables, and `tables.mjs` for baccarat, sic bo, big six
and casino hold'em. `craps.mjs`, `race.mjs` and `keno.mjs` cover the other games; `jackpot.mjs`, `ranking.mjs`,
`limits.mjs` and `placeholders.mjs` the jackpot, leaderboards, limits and PlaceholderAPI (`jackpot.mjs` and
`limits.mjs` also need `SERVER=/path/to/server`; `placeholders.mjs` needs PlaceholderAPI).

The server needs Paper 1.21.8, Vault, an economy plugin and Lucky Casino, `online-mode=false`, port 25670, and
must read console commands from a file (`tail -f cmds | java -jar paper.jar --nogui`).

```sh
npm install
CMDS=/path/to/server/cmds node slots.mjs   # or blackjack.mjs, roulette.mjs, tables.mjs
```

The bots give themselves money with `ballast set` (Ballast Economy). For another economy plugin, set
`SET_MONEY`, for example `SET_MONEY='eco set {player} {amount}'`.
