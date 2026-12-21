# JatikCases

Server-side Fabric mod for **Minecraft Java 1.21.11**. Players do not need to install this mod.

## Build

Requires Java 21 and Gradle 9.2.1 or newer. Run `gradle build`; the mod JAR is written to `build/libs/`.

GitHub Actions builds the project automatically on push, pull request, or manual dispatch. Download the JAR from **Actions → Build JatikCases → Artifacts**.

## Install

1. Install Fabric Loader for Minecraft 1.21.11 on the server.
2. Install Fabric API, LuckPerms (Fabric build), and EconomyCraft 1.11.0.
3. Put `jatikcases-1.0.0.jar` in the server `mods` folder.
4. Start the server once to create `config/jatikcases.json`.

## Commands

- `/csgo` — show case counts and opening commands.
- `/csgo donate` — open a donate case.
- `/csgo money` — open a money case.
- `csgo grant <online-player> <amount>` — console-only; grants that many **donate and money cases** to that player.
- `/csgo reload` — reload animation settings (permission level 4).

## Defaults

Donate ranks, low to high: Just, Deluxe, Raider, Klostriy, Jatik. Higher ranks have lower weights. Money rewards range from 1,000,000 to 100,000,000; larger rewards have lower weights.

The animation uses temporary server-side block-display and text-display entities, so players see it without installing a client mod. `durationTicks`, `radius`, `donateWeights`, and `moneyWeights` are configurable in `config/jatikcases.json`. Higher weights mean more common prizes; lower weights mean rarer prizes.

## Production warning

The mod compares its saved highest rank with the player's LuckPerms primary group (when the LuckPerms API is present). This protects players whose primary group is one of the configured ranks. If your server uses inherited rank groups but keeps a different primary group, test that setup before production and tell me the group structure so the check can be adapted. Rank values are 1=Just, 2=Deluxe, 3=Raider, 4=Klostriy, 5=Jatik.

`/csgo grant` currently requires the target player to be online and grants the same quantity of both case types. EconomyCraft is accessed through its public API reflectively; if unavailable, the mod logs the failure and does not claim the money was paid.

Test on a staging server and back up the world/config before production use.
