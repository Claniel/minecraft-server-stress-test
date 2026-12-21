# Server stress test report

**The server kept 20 TPS with up to 20 bots (mean 16.2 ms per tick, slowest window p95 44.6 ms).**

| | |
|---|---|
| Server | Paper 26.3 |
| Profile | mixed, 20 bots for 1m (bots joined over 30s, baseline 10s) |
| Area | world world, around 0, 0, radius 81 blocks |
| Started | 2026-12-21T21:18:55Z |
| Ended | 2026-12-21T21:20:06Z (time is up) |
| Bots | 20 joined, 0 refused at login, 0 kicked or lost |

## Summary

| Measure | Without bots | With bots |
|---|---:|---:|
| MSPT, mean | 1.59 ms | 16.24 ms |
| MSPT, p95 of the worst window | | 44.59 ms |
| Slowest tick | | 292.3 ms |
| TPS | 20.00 | 19.00 lowest |
| Most bots online | | 20 |
| Loaded chunks, peak | | 2088 |
| Entities, peak | | 578 |
| Heap used, peak | | 1708 of 3072 MB |
| New chunks generated | | 2634 |
| Blocks changed by bots | | 161 |
| Bots waiting for terrain | | 0.0% |
| Bot logic, per tick | | 0.34 ms |

## Over time

One row per sample. The bar is the mean MSPT, a full bar is 50 ms.

The spark columns are spark's own 10 second MSPT mean and the CPU use of the server process.

```text
  time  bots    mspt     p95    tps  chunks entities    new   spark   cpu  mspt
    5s     0    2.44    7.71  20.00       0        0      0    2.44    8%  #...................
   10s     0    0.63    0.80  20.00       0        0      0    0.67    5%  ....................
   15s     4   14.07   44.59  19.00      69       34     68    7.08   32%  ######..............
   20s     7   18.75   34.17  20.00     245      138    176   16.23   71%  ########............
   25s    11   14.68   28.30  20.00     485      221    240   16.68   73%  ######..............
   30s    14   14.24   22.57  20.00     713      245    228   14.47   62%  ######..............
   35s    17   17.60   31.30  19.99    1012      387    299   15.92   58%  #######.............
   40s    20   13.83   20.38  20.00    1171      403    159   15.71   48%  ######..............
   45s    20   17.59   23.19  20.00    1435      493    264   15.62   43%  #######.............
   50s    20   18.14   26.32  19.99    1674      462    251   17.78   50%  #######.............
   56s    20   16.88   23.68  20.00    1863      535    220   17.47   48%  #######.............
   61s    20   17.38   21.43  20.00    2033      578    246   17.12   48%  #######.............
   66s    20   16.71   21.66  20.00    2070      566    267   17.06   46%  #######.............
   70s    20   14.76   21.35  20.00    2088      536    216   15.91   41%  ######..............
```

## Where the tick time went

Estimated from 1910 looks at the main thread while a tick was running (every 10 ms).

| Part of the server | Share of tick time |
|---|---:|
| chunk system | 21.2% |
| chunk ticks and mob spawning | 17.5% |
| entities | 16.6% |
| players | 11.8% |
| mob AI and pathfinding | 11.7% |
| other server work | 11.6% |
| redstone | 3.5% |
| block entities | 2.4% |
| bot simulation (this plugin) | 2.2% |
| entity tracking | 1.0% |
| world generation | 0.5% |
| network | 0.1% |

No other plugin showed up in the samples.

## Hints

- **About 68% of the tick time was still free.** The mean tick took 16.24 ms of the 50 ms budget with 20 bots. Try a larger count to find the limit.
- **Chunk generation is a big cost.** 2634 new chunks were generated and bots waited for terrain 0% of the time. Pre-generate the world (for example with Chunky) and set a world border.
- **Simulation distance 10.** Chunks this close to a player tick: mobs, crops and redstone. 4 to 6 saves a lot of tick time.
- **Entities took 28% of the tick.** Lower entity activation ranges and mob caps, and look for mob farms with too many mobs.
- **Want more detail?** spark is installed: run /spark profiler start before the next test and /spark profiler stop after it.

More help: [Minecraft server optimization guide](https://claniel.github.io/minecraft-server-optimization/).

## Bots

| Bot | Profile | Moved (blocks) | Deaths | Waiting for terrain | Left |
|---|---|---:|---:|---:|---|
| Bot_Test01 | explore | 270.2 | 0 | 0.1% | at the end |
| Bot_Test02 | idle | 2.2 | 0 | 0.0% | at the end |
| Bot_Test03 | farm | 10.6 | 0 | 0.0% | at the end |
| Bot_Test04 | build | 64.0 | 0 | 0.0% | at the end |
| Bot_Test05 | fight | 217.7 | 0 | 0.0% | at the end |
| Bot_Test06 | explore | 266.1 | 1 | 0.0% | at the end |
| Bot_Test07 | idle | 2.3 | 0 | 0.0% | at the end |
| Bot_Test08 | fight | 193.1 | 0 | 0.0% | at the end |
| Bot_Test09 | build | 37.5 | 0 | 0.0% | at the end |
| Bot_Test10 | idle | 1.8 | 0 | 0.0% | at the end |
| Bot_Test11 | explore | 193.3 | 0 | 0.0% | at the end |
| Bot_Test12 | fight | 159.9 | 0 | 0.0% | at the end |
| Bot_Test13 | idle | 5.8 | 0 | 0.0% | at the end |
| Bot_Test14 | explore | 76.6 | 0 | 0.0% | at the end |
| Bot_Test15 | build | 78.2 | 0 | 0.0% | at the end |
| Bot_Test16 | elytra | 1119.3 | 0 | 0.0% | at the end |
| Bot_Test17 | explore | 142.7 | 2 | 0.0% | at the end |
| Bot_Test18 | idle | 0.0 | 0 | 0.0% | at the end |
| Bot_Test19 | farm | 14.0 | 0 | 0.0% | at the end |
| Bot_Test20 | build | 0.0 | 0 | 0.0% | at the end |

## Cleanup

- 20 bots removed, 0 player files deleted, 20 name cache entries removed.
- 161 blocks restored, 1 mobs and 2 dropped items removed.
- Bot files left on disk after cleanup: 0.

## About these numbers

- Bots are server side players with an in memory connection. The server runs its normal player code for them: login, movement packets, chunk loading, block changes, combat and chat.
- Packets to bots are counted and dropped instead of being encoded and sent, so real players cost a bit more (network threads and bandwidth).
- Bots never show up in the server list ping or the query protocol, so they cannot inflate player counts on server lists.
- New chunks, item drops and other plugins' data about the bots can stay after the test. Run tests on a copy of your world.
