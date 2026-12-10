rootProject.name = "LuckyCasino"

// core: the games themselves (rules, odds, payouts) with no server API, so they can be tested on their own.
// paper: the plugin, with the tables in the world, the menus and the resource pack.
include(":core", ":paper")
