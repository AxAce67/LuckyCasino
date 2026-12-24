# Changelog

All notable changes to this project are documented here. Versions follow
[Semantic Versioning](https://semver.org/).

## 0.1.4 - 2026-12-24

- New look for the chat, the same as in the author's other plugins: a mark shows at a glance whether something worked, help has one command per line, and buttons can be clicked. The `[Casino]` in front of each line is gone

## 0.1.3 - 2026-12-24

- Works on Paper 1.21.1 to 1.21.7 too

## 0.1.2 - 2026-12-23

- Fixed: at the casino hold'em table, the ante of a finished hand was still counted in the next one, so a lost ante could be taken back and a player could gain money
- Fixed: two quick clicks in a menu counted as three, betting one chip too many
- Fixed: marking a number at the keno lounge while a draw from its menu was on the board filled the log with errors
- Fixed: a `tables.yml`, `stats.yml` or `jackpot.yml` that cannot be read was written over with an empty one; it is now kept aside, and a crash while saving no longer damages the file
- Fixed: walking away from craps with a pass line bet on a point said every second that the bets were taken back
- `/casino reload` says where the mistake in `config.yml` is, ends rounds in open menus first, and applies new blackjack decks at the tables

## 0.1.1 - 2026-12-23

- Sends anonymous usage statistics to bStats; turn it off in `plugins/bStats/config.yml`
- Fixed: a server stopping in the middle of a round could leave bets unpaid, along with those at every other table
- Fixed: one table, menu or payment that fails no longer keeps the others from being paid
- Rounds in progress are paid before the economy plugin stops, and an economy plugin that is replaced is picked up
- `/casino odds` and `/casino top` work before an economy plugin is there
- The statistics are written without holding up the server

## 0.1.0 - 2026-12-12

First version.

- Ten games on tables in the world and in menus: slots, blackjack, roulette, baccarat, sic bo, big six, casino hold'em, craps, horse racing and keno
- Progressive jackpot on the slots
- Leaderboards (`/casino top` and a board in the world), player records, VIP ranks with a weekly rebate
- Big wins in chat and on Discord
- Daily bet and loss caps for the server; a player's own loss limit and break
- `/casino odds` with the exact return of every game
- Play log (CSV per day) and `/casino log`
- PlaceholderAPI
- Resource pack with 3D models, handed out by the plugin; tables built from blocks for players without it
- English and Japanese, per player
