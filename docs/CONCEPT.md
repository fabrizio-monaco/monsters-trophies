# Monsters' Trophies: Paper plugin concept

A plugin version of the 2015 map by Skywebz, played on the original map.
**Principle:** original rules and numbers are the default. Changes are listed in section 3, and each one that affects gameplay can be switched off.

**Target:** Paper 26.3 (newest version with stable builds as of 2026-12-27; 26.4.1 is still beta), Java 25, one match at a time.

## 1. Match flow

1. **Lobby:** players step on a team spot, or spectate. A team marks itself ready.
2. **Start:** players are sent to their base with stone sword, stone pickaxe, dyed leather armour and their monster's head. 30 seconds of resistance.
3. **Farm:** cross to the opposite base to reach your own mine and arena.
4. **Build up:** buy gear, bridge blocks and a Beheader.
5. **Raid:** bridge to the central jump pad, climb the tower, take a head, run home.
6. **Win:** the first team to place all three opposing heads wins. The map resets after 30 seconds.

## 2. Original rules to keep

### Teams

| Team | Base (x, z) | Mine and arena are at |
|---|---|---|
| Cave Spider | 1012, -674 | Slime's base |
| Blaze | 1081, -674 | Enderman's base |
| Enderman | 1012, -605 | Blaze's base |
| Slime | 1081, -605 | Cave Spider's base |

There are two bridge routes to the centre. Cave Spider and Blaze share the north one; Enderman and Slime share the south one. This creates early fights and should stay.

With fewer than four teams, all four heads are still on the tower and three are still needed.

### Resources (per team)

| Source | Reward | Rate |
|---|---|---|
| 5 lapis ores | 1 lapis | 1 min respawn |
| 3 emerald ores | 1 emerald | 2 min respawn |
| 3 diamond ores (one hidden) | 1 diamond | 3 min respawn |
| Zombie | 1 nugget | 2 per 10 s |
| Skeleton | 1 nugget, 1 arrow | 1 per 20 s |
| Zombified Piglin | 3 nuggets | 1 per min |
| Witch | 5 nuggets, 1 emerald | 1 per 3 min |
| Player kill | 2 levels | - |
| Tower chest | bonus resources | once per match |

Mobs only spawn while a player is near that arena.

### Shop

Stand on the diamond block for 3 seconds to enter. Purchases use the existing signs.

| Item | Price |
|---|---|
| Iron boots / leggings / chestplate | 4 / 7 / 8 nuggets |
| Diamond boots / leggings / chestplate | 8 / 14 / 16 nuggets |
| Gold boots (Feather Falling V) | 4 nuggets |
| Gold leggings (Thorns II) | 7 nuggets |
| Gold chestplate (+3 hearts) | 8 nuggets |
| Iron sword / gold sword (Sharpness III) | 5 / 8 nuggets |
| Diamond sword | 3 diamonds |
| Bow / Infinity bow | 3 emeralds / 3 diamonds |
| Arrow | 1 nugget |
| Iron pickaxe (Unbreaking II) / gold pickaxe (Efficiency III) | 7 / 8 nuggets |
| Diamond pickaxe (also breaks bridges) | 3 diamonds |
| 8 bridge blocks | 4 nuggets |
| Bookshelf | 5 lapis |
| 1 level (tower only) | 2 lapis |
| **Beheader** (one use) | 2 diamonds |

| Team | Permanent item (4 emeralds) | Consumable (2 emeralds) |
|---|---|---|
| Slime | Sticky Ball: no knockback while held | Sticky Potion: stuns for 15 s, target deals and takes almost no damage |
| Cave Spider | Spider Legs: +30% speed while held | Spider Poison: splash poison |
| Blaze | Flaming Rod: sets enemies on fire | Flaming Wall: Resistance II and Fire Resistance |
| Enderman | Dragon Staff: strong knockback | Dragon's Cheer: Strength |

### Heads

- Only a Beheader can take a head from the tower. A team cannot collect its own.
- The theft is announced, and the thief's whole team cannot mine for 2 minutes.
- The head reappears on the tower after 60 seconds, so several teams can hold the same head.
- A placed head is locked in permanently and cannot be stolen back (changed in section 9).
- **Catch-up rule:** each player on the team whose head was returned gets 10 nuggets.
- A Guardian on the tower attacks campers.

### Death

- **First 30 minutes:** lose diamonds, emeralds, lapis, nuggets, arrows, bridge blocks, heads and Beheader. Armour, weapons and tools are kept.
- **After 30 minutes:** lose only heads and the Beheader, and all ores respawn in 1 minute.
- The original chat message omits the Beheader; ours will mention it.

## 3. Improvements

### On by default

| Change | Why |
|---|---|
| Sidebar: heads returned per team, match time, time to the 30-minute phase | Progress was only visible in chat |
| Boss bar for the 2-minute mining block, action bar for the 3-second shop teleport | Both timers were invisible |
| Clear "bought" / "you need 2 more" sign feedback | Signs failed silently |
| Real ore blocks instead of recoloured clay, tuned to the original mining speed | Playable without the resource pack |
| Automatic countdown when all occupied teams are ready | No OP needed to start |
| Reconnecting within 3 minutes restores team and inventory | A crash no longer ruins a match |
| If only one team is left, it wins | No abandoned matches |
| 3 seconds of spawn protection, ended by attacking | Limits spawn killing |
| Reliable reset of every changed block | The original only cleared fixed areas |

### Optional, off by default

| Option | Effect |
|---|---|
| Carrier glow | Head carriers glow briefly every 15 seconds |
| Time limit | After 60 minutes, most returned heads wins |
| Short game | With 2 or 3 teams, only heads of teams in play count |

The original settings stay: difficulty, regeneration, start resistance, Beheader loss on death, 30-minute phase, day/night.

## 4. 1.8-style combat

- No attack cooldown and no sweep attacks.
- 1.8 weapon damage and Sharpness values.
- Off-hand disabled; no shields.
- Sword blocking if it feels right in testing.
- Knockback and regeneration tuned towards 1.8. An exact match is not possible for every detail, so this needs playtesting.

## 5. Map

- `reference/` is never modified; we work on a converted copy.
- The bases, tower, mines, arenas, shops and lobby stay as built.
- The command blocks are removed from the copy, as the plugin replaces them.
- The resource pack becomes an optional visual extra and is ported last.
- One region file (`r.4.3.mca`) is truncated, but it lies far outside the play area.

**Main risk:** converting an 11-year-old world across this many versions. It is therefore the first step.

## 6. Technical outline

| Part | Responsibility |
|---|---|
| `game` | Match state, teams, timers, win check |
| `map` | Locations, block tracking, reset |
| `trophy` | Tower heads, Beheader, returning heads |
| `resource` | Ores, arenas, rewards |
| `shop` | Signs, prices, special items |
| `combat` | 1.8-style rules |
| `ui` | Sidebar, boss bar, messages |

Prices and timers live in `config.yml`, locations in code, and messages in `lang/*.properties` (English and German). Match state is held in one object, so several matches could be added later.

## 7. Build order

1. Convert the map and check it in game.
2. Lobby, teams, start, reset.
3. Heads, Beheader, win condition: **first playable version**.
4. Mines, arenas, shop, death rules: **full original game**.
5. 1.8 combat and the improvements.
6. Tutorial, resource pack, playtest balancing.

## 8. Differences from the original as built

- Dragon's Cheer uses modern Strength II, not the 1.8 formula.
- Bridge blocks are concrete in the team colour.
- Splash potions do not affect the thrower's teammates.
- Trophies cannot be stored in chests.
- An arena holds at most 14 monsters.
- The original resource pack has not been ported; the game does not need it.
- The default arena is a rebuilt version of the map with the same routes and positions. The original look remains available as `map: classic`.
- Monster heads are only ever trophies. Players wear a block mask in their team's style, and a stolen trophy floats, labelled, above its carrier.
- Computer opponents take over free teams (`Bots`, `Bot`, `Paths`). They walk, bridge, steal and fight in the arena; they mine their real ores, earn nuggets over time in their arena and pay the same prices as players. Bots of different teams get into short skirmishes everywhere and then leave each other alone for a while. Except on the hard level they leave players alone who only gather resources. Matches with them are not counted in the statistics.
- Computer players can fill up teams of people. They leave the mine to people of their team and wait with a theft until those are done mining. From the normal level on they buy a bow, arrows and their team's potion, on the hard level also the special item, at shop prices. Sticky Potions are only thrown at thieves.
- After a match a board beside the winners' monster shows kills, deaths, thefts, returned trophies and stopped thieves of everyone.

## 9. Fair play and events

Unlike the changes above, these alter the original rules. `settings.chase` and `settings.events` switch the two larger parts off.

**The chase (`chase`)**

- Nobody loses anything when their head is stolen, so the owners get no alarm. That is kept for thefts from a base. The thief's team sees that it has a trophy, everyone else is offered a bounty. Only a theft that would decide the match gets a large title: match point.
- Thieves lose the usual speed bonus, show up on the locator bar, and glow at match point. They cannot enter their mine, arena or shop.
- A stopped thief drops the trophy where they last stood. It lies there for 25 seconds: rivals can take it, its owners can recover it for a reward. Throwing it to a team mate works, picking it up again oneself takes 5 seconds.
- Logging out during a fight, or with a trophy, counts as a defeat or drops the trophy.

**Always on**

- The winner of a fight gets half of the resources the loser would have lost anyway. Pushing someone off a bridge counts as a kill.
- Bridge blocks cannot be placed at gates, pedestals, jump pads, shops and on the tower. Before, a team could wall in the gate of an enemy's mine, which holds the diamonds needed for the only pickaxe that breaks the wall.
- Nobody can attack or shoot while the glide pads make them invulnerable. Leaving mine or arena gives 3 seconds of protection.
- Sticky Potion: 6 instead of 15 seconds, then 10 seconds of immunity. Sticky Ball: 60 % instead of full knockback resistance. The hidden bow has Punch II instead of V.
- A team cannot steal a trophy it has already returned.
- Rescue Feather (3 nuggets, one at the start): throws a falling player back up, 20 seconds cooldown. Computer players do not use it.

**Events (`events`)**, about every 4 minutes in random order: supply crates at two opposite edges, so that each team has one equally close; gold rush; moon jump; bounty on a member of the leading team.

**Stealing from bases (`home-raids`)**: with a Beheader a trophy can be taken from another team's pedestal, or a team can free its own head there. This time the owners do get an alarm. A trophy is safe for 2 minutes after it was placed, and the others for 2 minutes after a team has lost one. The usual 2-minute lock applies to the thief's team. Computer players do this from the normal level on, more often against a team that is about to win.

**Sharing**: computer players in a team with people mine all ores while no one else of the team is in the mine, and put half of the gems and nuggets, all lapis and everything they cannot use into the chest of the team's shop. Computer opponents spend their resources on a Beheader, gear, bridge blocks, bow and team items; whoever defeats them gets half of the rest.

**Wording**: a head is captured from the tower, snatched from a carrier, and stolen from a base.
