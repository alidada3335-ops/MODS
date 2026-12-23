# Economy System (Fabric, Minecraft 1.21.11)

## Build the jar
Option A (GitHub, nothing to install): upload this folder's contents to a new GitHub repo,
including the .github folder. Open the Actions tab, open the "Build mod" run,
and download the "economy-mod" artifact.

Option B (your PC): install JDK 21 and Gradle 9.2.1, then run `gradle build`.
The jar is in build/libs/ (use the one without "sources" in the name).

## Install
Put the jar and Fabric API (1.21.11) in the mods folder, with Fabric Loader installed.

## Commands
/balance [player]        /pay <player> <amount>     /baltop
/daily                   /shop                      /buy <item> [amount]
/sell hand | all         /worth
/market sell <price>     /market list [page]        /market buy <id>     /market cancel <id>
/eco give|take|set <player> <amount>   (operators only)

## Settings
config/economy.json is created on first start (currency, rewards, prices).
Restart after editing. Balances and listings are saved in <world>/economy.json.
