# Changelog

All notable changes to this project are documented here. Versions follow
[Semantic Versioning](https://semver.org/).

## 0.2.4 - 2026-12-30

### Fixed

- Included the bStats license in the plugin jar

## 0.2.3 - 2026-12-30

### Fixed

- A failed jackpot payment could put the winnings back in the pot while still leaving them owed to the winner
- Games could show a successful payout even when the economy plugin refused the deposit
- A damaged data file could be overwritten if the server failed to make a backup

## 0.2.2 - 2026-12-27

### Changed

- Japanese: the signs at the tables use a plainer word for the betting board

## 0.2.1 - 2026-12-25

### Fixed

- At a table with several players, someone who took their bets back and bet again still counted as ready, so the round could start before they were

## 0.2.0 - 2026-12-25

### Added

- Admins and the console are told when a new version is out, with a link to what changed. `update-check: false` turns that off

## 0.1.4 - 2026-12-24

### Changed

- New look for the chat: a mark shows whether something worked, and commands can be clicked
- The `[Casino]` in front of each line is gone

## 0.1.3 - 2026-12-24

### Added

- Works on Paper 1.21.1 to 1.21.7 too

## 0.1.2 - 2026-12-23

### Changed

- `/casino reload` says where the mistake in `config.yml` is, and ends rounds in open menus first
- `/casino reload` applies new blackjack decks at the tables too

### Fixed

- At the casino hold'em table, the ante of a finished hand was still counted in the next one, so a player could gain money
- Two quick clicks in a menu counted as three, betting one chip too many
- Marking a number at the keno lounge while a draw from its menu was on the board filled the log with errors
- A `tables.yml`, `stats.yml` or `jackpot.yml` that could not be read was written over with an empty one
- A crash while saving could damage those files
- Walking away from craps with a pass line bet on a point said every second that the bets were taken back

## 0.1.1 - 2026-12-23

### Added

- Sends anonymous usage statistics to bStats; turn it off in `plugins/bStats/config.yml`

### Changed

- Rounds in progress are paid before the economy plugin stops
- An economy plugin that is replaced is picked up
- `/casino odds` and `/casino top` work before an economy plugin is there
- The statistics are written without holding up the server

### Fixed

- A server stopping in the middle of a round could leave bets unpaid, along with those at every other table
- One table, menu or payment that failed kept the others from being paid

## 0.1.0 - 2026-12-12

First version.

### Added

- Ten games on tables in the world and in menus: slots, blackjack, roulette, baccarat, sic bo, big six, casino hold'em, craps, horse racing and keno
- Progressive jackpot on the slots
- Leaderboards (`/casino top` and a board in the world) and player records
- VIP ranks with a weekly rebate
- Big wins in chat and on Discord
- Daily bet and loss caps for the server; a player's own loss limit and break
- `/casino odds` with the exact return of every game
- Play log (CSV per day) and `/casino log`
- Works with PlaceholderAPI
- Resource pack with 3D models, handed out by the plugin; tables built from blocks for players without it
- English and Japanese, per player
