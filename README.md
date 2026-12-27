# Monsters' Trophies

A Paper plugin that rebuilds the 2015 command-block map by Skywebz for 2 to 4 teams. Steal the other monsters' heads from the tower and bring them home to win.

## Requirements

- Paper 26.3 and Java 25
- Minecraft client 26.3; no mods or resource pack needed

## Install

Copy `build/libs/monsters-trophies-1.0.0.jar` into the server's `plugins` folder and start the server. The arena is inside the jar and loads as its own world; your other worlds are not changed. The arena is unpacked afresh on every start, so do not build in it.

## Play

1. Click a monster in the lobby or use `/mt teams`.
2. Click ready or use `/mt ready`. The countdown starts when every occupied team is ready.

| Command | Effect |
|---|---|
| `/mt` or `/mt guide` | How to play |
| `/mt join <team>`, `/mt leave` | Choose or leave a team |
| `/mt ready` | Ready or not ready |
| `/mt bots` | Play against the computer (dialog) |
| `/mt bots <0-3> [easy\|normal\|hard] [1-3] [solo]` | The same as a command: opposing teams, level, players per team; 0 removes them. Your own team is filled up to the same size unless you add `solo` |
| `/mt tour` | Camera flight over the arena |
| `/mt stats` | Your statistics |
| `/mt settings`, `start`, `stop`, `skip <seconds>` | Admins only (`monsterstrophies.admin`) |

Prices, timers and rules are in the plugin's `config.yml`. Texts are in English and German, chosen by each player's game language.

## Maps

`map: modern` (default) or `map: classic` in `config.yml` selects the rebuilt or the original arena after a restart. Routes, distances and all functional positions are the same. `docs/preview.png` shows rendered previews.

The modern map is generated from the classic one and checks its own routes:

    python tools/map/build.py src/main/resources/maps/classic.zip src/main/resources/maps/modern.zip

It needs Python with numpy and scipy. Do not decorate with lapis blocks or lime, blue, orange or purple concrete: bridges can be attached to them.

### Map files are not in this repository

The arena is based on the original map by Skywebz, and there is no known permission to redistribute it. Before building, put `classic.zip` and `modern.zip` into `src/main/resources/maps/`.

## Build and test

    ./gradlew build

`tools/playtest*.py` play matches with bots against a local test server in offline mode. Never run a public server in offline mode.
