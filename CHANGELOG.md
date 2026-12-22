# Changelog

All notable changes to this project are documented here. Versions follow
[Semantic Versioning](https://semver.org/).

## Unreleased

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
