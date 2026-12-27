# Monsters' Trophies

Two to four monster teams, one tower: capture the heads of the other teams and bring them home. A Paper plugin with its own arena, 1.8-style combat and computer opponents, so you can also play alone.

A modern remake of the 2015 map by **Skywebz**. See [CREDITS.md](CREDITS.md).

![Preview of the arena](docs/preview.png)

## Quick start

**No server yet?** Download `monsters-trophies-server-….zip` from the [latest release](https://github.com/fabrizio-monaco/monsters-trophies/releases/latest) and unpack it.

1. Install [Java 25](https://adoptium.net).
2. Windows: double-click `start.bat`. Linux and macOS: run `./start.sh`. The first start downloads the Paper server and asks you to accept Mojang's EULA.
3. Type `whitelist add YourName` and `op YourName` into the server window.
4. Join `localhost` with Minecraft 26.3. No mods or resource pack needed.

**Already running Paper 26.3?** Put `monsters-trophies-….jar` from the release into the `plugins` folder and restart. The arena loads as its own world; your other worlds are not changed, but players join in the arena. It is unpacked afresh on every start, so do not build in it.

**Auf Deutsch:** ZIP aus dem [neuesten Release](https://github.com/fabrizio-monaco/monsters-trophies/releases/latest) entpacken, Java 25 installieren, `start.bat` oder `start.sh` starten. Die Anleitung liegt als `README.txt` bei, das Spiel selbst ist auf Deutsch und Englisch.

## Play

Capture heads from the tower with a Beheader and place them on your pedestals. Carriers can be stopped, and their trophies snatched; unprotected trophies can even be stolen from bases. Every few minutes an event such as a gold rush or supply crates shakes things up. Computer team mates share what they gather through the team chest.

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

## Build

    ./gradlew build

This creates the plugin in `build/libs` and the server pack in `build/distributions`. Pushing a tag such as `v1.0.0` publishes both as a release.

## Develop

- `docs/CONCEPT.md` describes the rules and what differs from the original.
- `tools/playtest*.py` play matches with bots against a local test server in offline mode. Never run a public server in offline mode.
- `tools/map/build.py <original.zip> <arena.zip>` generates the arena from the original map, which is not included, and checks that all routes still work. It needs Python with numpy and scipy. Do not decorate with lapis blocks or lime, blue, orange or purple concrete: bridges can be attached to them.

## License

The code is available under the [MIT License](LICENSE). The arena (`src/main/resources/maps`) and its pictures are not covered by it: they are based on the map by Skywebz, see [CREDITS.md](CREDITS.md).
