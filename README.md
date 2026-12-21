# Minecraft Server Stress Test: fake players for Paper and Purpur

**Find out how many players your Minecraft server can really take.** ServerStressTest is a Paper plugin that adds fake players inside your own server. They walk, sprint, fly, mine, build, fight mobs, visit farms and chat, and the plugin measures the lag they cause: MSPT, TPS, chunks, entities, memory and the slowest plugins. At the end you get a Markdown and JSON lag report with the bot count where the server fell below 20 TPS.

[![CI](https://github.com/Claniel/minecraft-server-stress-test/actions/workflows/ci.yml/badge.svg)](https://github.com/Claniel/minecraft-server-stress-test/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/Claniel/minecraft-server-stress-test)](https://github.com/Claniel/minecraft-server-stress-test/releases/latest)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

```text
/stresstest start 50 mixed 5m
```

![MSPT and bots online over time in a real CI run on Paper 26.3 with 20 bots](docs/demo.svg)

## A real report

This comes from a CI run: Paper 26.3 on a GitHub Actions runner (4 CPU threads, 3 GB heap, a fresh world), `/stresstest start 20 mixed 60s`. The plugin wrote:

> **The server kept 20 TPS with up to 20 bots (mean 16.2 ms per tick, slowest window p95 44.6 ms).**

| Measure | Without bots | With bots |
|---|---:|---:|
| MSPT, mean | 1.59 ms | 16.24 ms |
| MSPT, p95 of the worst window | | 44.59 ms |
| TPS | 20.00 | 19.00 lowest |
| Loaded chunks, peak | | 2088 |
| Entities, peak | | 578 |
| New chunks generated | | 2634 |
| Blocks changed by bots | | 161 |
| Bot logic, per tick | | 0.34 ms |

The full report also has a row per 5 seconds with spark's numbers, where the tick time went (by part of the server and by plugin), what each bot did, the cleanup and hints: [Markdown](docs/demo/report.md), [JSON](docs/demo/report.json) or [on the site](https://claniel.github.io/minecraft-server-stress-test/report.html).

## Install

Paper or Purpur 26.3 or 1.21.11. Put the jar in `plugins/` and restart:

```bash
curl -fLo plugins/ServerStressTest.jar https://github.com/Claniel/minecraft-server-stress-test/releases/latest/download/ServerStressTest.jar
```

Then, as an operator or in the console:

```text
/stresstest start 20 mixed 60s
```

The first 10 seconds are measured without bots, then 20 bots join over 30 seconds, and after 60 seconds they leave by themselves. The report is in `plugins/ServerStressTest/reports/`.

Run tests on a copy of your world if you can. Bots break and place blocks (put back after the test) and explore, so new chunks are generated (those stay).

## Commands

All commands need `serverstresstest.command` (operators only by default). The alias is `/sst`.

| Command | What it does |
|---|---|
| `/stresstest start <bots> [profile] [duration] [options]` | Start a test. Profile and duration in any order. |
| `/stresstest stop` | Stop now. Bots leave, cleanup runs, the report is written. |
| `/stresstest status` | Bots online, time left, last MSPT and TPS. |
| `/stresstest report` | The result and the hints of the last test. |
| `/stresstest profiles` | List the profiles. |
| `/stresstest reload` | Reload `config.yml` (not during a test). |

Options for `start`:

| Option | Example | Meaning |
|---|---|---|
| `radius=` | `radius=200` | Bots join on a disc of this radius (blocks). |
| `spacing=` | `spacing=48` | Or set the space between bots, the radius follows from the count. Default 32. |
| `world=` | `world=world_nether` | The world to test. Default: the main world. |
| `center=` | `center=1200,-300` or `center=spawn` | Middle of the test area. Default: world spawn. |
| `ramp=` | `ramp=1m` | Bots join over this time. Default 30s, at most half the test. |
| `baseline=` | `baseline=30s` | Measure this long without bots first. Default 10s. |

Examples:

```text
/stresstest start 100 explore 10m radius=500
/stresstest start 30 elytra 5m world=world_nether
/stresstest start 40 farm 15m center=850,-1200
/stresstest start 60 mixed 30m ramp=10m
```

## Test profiles

| Profile | Bots do | Good for testing |
|---|---|---|
| `idle` | Stand around, look about, a step now and then | The cost of players alone: tab list, tracking, keep alive |
| `explore` | Walk and sprint outwards in their own direction | Chunk loading and world generation |
| `elytra` | Fly in straight lines at elytra and rocket speed | The worst case for chunk generation and sending |
| `build` | Dig tunnels, bridge gaps, build low walls | Block changes, drops, lighting, protection and logging plugins |
| `fight` | Hunt hostile mobs with a sword (spawn a husk if none are around) | Combat, mob AI, damage and death handling |
| `farm` | Go to hoppers, furnaces, spawners and animals in loaded chunks and wait there | Farms and redstone that tick while players are near |
| `chat` | Chat and run commands | Chat, command and anti spam plugins |
| `mixed` | All of the above, by weight (explore 30, idle 20, build 15, fight 15, farm 10, elytra 5, chat 5) | A realistic evening on a survival server |

The bots are server side players. The server runs its normal code for them: login and join events, movement packets with the usual checks, chunk loading around them, block breaking and placing, attacks, deaths and respawns, chat and commands. The plugin plays the part of the game client: it computes walking, jumping, swimming and flying with gravity and block collisions, and answers teleports and keep alives like a client.

## What is measured

Every 5 seconds the plugin writes one sample:

- **MSPT** (milliseconds per tick: mean, 95th percentile and slowest tick) and **TPS**, from Paper's tick events. spark's MSPT, TPS and CPU numbers are added too (spark comes with Paper and Purpur, or as a plugin).
- **Loaded chunks**, **new chunks generated**, **entities** and **block entities** in all worlds.
- **Memory**: used and maximum Java heap.
- **Bots**: how many are online, how fast they move, how often they wait for terrain to load, blocks they changed and packets the server sent to them.
- **Where the tick time goes**: a light sampler looks at the main thread during ticks and counts time per plugin and per part of the server (entities, mob AI, chunk system, block entities, redstone, players, lighting and more). For a full profile use spark alongside.

## The report

When a test ends, two files are written to `plugins/ServerStressTest/reports/`:

- `20260101-120000-mixed-50.md`: the summary for people, a table with all samples, where the tick time went and hints.
- `20260101-120000-mixed-50.json`: the same numbers for tools and spreadsheets.

The report says at which bot count MSPT first went over 50 ms (below 20 TPS). If the server kept up, it gives an estimate from a straight line through the samples, clearly marked as an estimate. The hints point to the [Minecraft server optimization guide](https://claniel.github.io/minecraft-server-optimization/): view and simulation distance, pre generating the world, entity and redstone costs, memory and plugins that used a lot of the tick.

## Safety and abuse prevention

This plugin is for testing your own server. It is built so it cannot be used to fake a player count or to attack anyone:

- **Bots never show up in the server list ping or the query protocol.** Not in the player count and not in the player sample, so server list websites and the multiplayer screen only see real players. The plugin removes bots first thing in the ping event and checks again last, in case another plugin put them back. This is tested in CI against a real server, from the outside, with the same protocols list websites use.
- **Bots are clearly marked.** Names are always `Bot_<base><number>` (for example `Bot_Test01`) and the tab list shows `[Bot] Test01` in gray. Only the base can be configured, 1 to 8 letters or digits, so bots can never look like a real player.
- **No network at all.** Bots have an in memory connection with no socket. Packets for them are counted and dropped. The plugin has no networking code and cannot connect bots, or anything else, to another server or address.
- **Hard limits.** At most 500 bots and 2 hours per test, whatever the config says. The defaults are 100 bots and 30 minutes.
- **Every test stops by itself** when its duration is over, plus a safety limit on top.
- **Everyone can see it.** The console gets a warning when a test starts and every minute while it runs. Operators (`serverstresstest.notify`) see a red boss bar with the time left and get a message when they join during a test.
- **Operators only** by default.

Other plugins that count `Bukkit.getOnlinePlayers()` (for example bStats or a scoreboard) see the bots while a test runs. They are gone the moment the test ends.

## Cleanup

When a test ends, or is stopped, or the server shuts down:

- Bots leave like players that quit. They are created with saving turned off, so no player data, statistics or advancements are written. The cleanup still checks the world folders and deletes any file named after a bot id.
- Bot ids are random per test and never match a real player, so no old data is ever loaded or touched.
- Bot names are removed from the server's name cache (`usercache.json`) and from scoreboards.
- Blocks the bots broke or placed are put back, if nobody changed them since. Husks the fight bots spawned and items the bots dropped are removed.
- Files other plugins wrote for the bots (named after a bot id, for example `plugins/<Plugin>/userdata/<id>.yml`) are deleted. Turn that off with `cleanup.other-plugin-files: false`.
- If the server crashes during a test, the bot ids are still on disk and the cleanup runs at the next start.

What stays: newly generated chunks, and data other plugins keep in a database (for example a permissions or economy database may have entries for the bots). That is why a copy of the world is the best place for a test.

## Supported servers

| Server | Status |
|---|---|
| Paper 26.3 (Java 25) | Supported, tested in CI |
| Paper 1.21.11 (Java 21) | Supported, tested in CI |
| Purpur 26.3 and 1.21.11 | Supported, tested in CI |
| Paper 26.4.1 (alpha) | Not supported yet. The plugin tries the 26.3 bridge with a warning; if it does not fit, the test ends with a clear message. CI runs it as an experimental job. |
| Folia | Not supported. The plugin turns itself off with a message (checked in CI). |
| Spigot, CraftBukkit | Not supported. The plugin turns itself off with a message. |

**Why not Folia?** Folia ticks each region of the world on its own thread. The bots, the tick timing and the report all assume one main thread, so the numbers would be wrong and the bots would need a different design.

**Why not Spigot?** The bots are made with the server's internals (Mojang names, through paperweight), and the plugin measures ticks with Paper's tick events. Spigot uses other internal names and has no such events, so it would be a second plugin, not a port.

## How close is this to real players?

Close for the server side, which is where lag comes from: the server runs the same player code, loads the same chunks and runs the same events and plugins. The differences:

- Packets to bots are dropped instead of being encoded, compressed and sent. Real players cost a bit more on the network threads and in bandwidth.
- Movement is computed by the plugin in a simpler way than the game client. The server checks every move like for a real player and corrects the bot if it disagrees.
- Elytra bots fly like creative flight at elytra and rocket speed instead of gliding.
- Bots do not open inventories, trade with villagers, ride or use most items.

So treat the bot count in the report as an upper limit, and plan for some headroom.

## Configuration

`plugins/ServerStressTest/config.yml` is created on the first start and explains every setting: limits, default profile and duration, baseline, ramp, sample interval, bot view distance, chat messages and commands, the mix weights and the cleanup. See [config.yml](plugin/src/main/resources/config.yml).

## FAQ

**Can bots inflate my player count on server lists?**
No. Bots are removed from the server list ping and the query protocol, both the count and the sample. That is tested in CI on every change.

**Can I run it on my live server?**
You can, but bots cause real lag (that is the point) and change blocks while they run. A copy of the world on the same machine gives the same numbers without risk. Stop a test at any time with `/stresstest stop`.

**Do bots need accounts or online mode off?**
No. Bots never log in over the network, so they work in online mode and behind a proxy. They also skip the whitelist, but login plugins see them through the normal pre login event and can refuse them.

**Does it work with Velocity or BungeeCord?**
Install it on the backend server you want to test. Bots exist only on that server; the proxy never sees them.

**How many bots should I use?**
Start with your usual player count, then double it. Use `ramp=` to add bots slowly, so the report shows where the server starts to fall behind.

**Does it work with spark?**
Yes. spark comes with Paper and Purpur, and its numbers are added to every sample. Run `/spark profiler start` during a test for a full profile.

**Where do the hints come from?**
From the numbers of the test, with links to the [optimization guide](https://claniel.github.io/minecraft-server-optimization/). Nothing is downloaded; the plugin works offline.

## Building from source

Java 25 and about 4 GB of free memory (paperweight sets up the server sources once):

```bash
./gradlew build
```

The jar is `plugin/build/libs/ServerStressTest-<version>.jar`. CI builds it, runs the unit tests and then starts real Paper, Purpur and Folia servers with the jar and real bots.

## Related projects

- [Minecraft server optimization guide](https://claniel.github.io/minecraft-server-optimization/): settings, JVM flags and plugin advice for Paper, Purpur and others. The report hints link here.
- [minecraft-server-agent-skills](https://github.com/Claniel/minecraft-server-agent-skills): skills for AI coding agents to set up, tune and debug Minecraft servers and plugins.

## Contributing

Bug reports, ideas and pull requests are welcome. See [CONTRIBUTING.md](CONTRIBUTING.md). Security issues: see [SECURITY.md](SECURITY.md).

## License

[MIT](LICENSE)
