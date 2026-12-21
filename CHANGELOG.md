# Changelog

All notable changes are listed here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses [Semantic Versioning](https://semver.org/).

## [1.0.0] - 2026-12-21

### Added

- `/stresstest start <bots> [profile] [duration]` with `radius=`, `spacing=`, `world=`, `center=`, `ramp=` and `baseline=`, plus `stop`, `status`, `report`, `profiles` and `reload`.
- Bots as real server side players with an in memory connection, for Paper and Purpur 26.3 and 1.21.11.
- Profiles: idle, explore, elytra, build, fight, farm, chat and mixed.
- Samples every 5 seconds: MSPT, TPS, chunks, new chunks, entities, block entities, memory, bot movement, plus spark's MSPT, TPS and CPU numbers (spark comes with Paper and Purpur).
- A main thread sampler that shows which plugins and which parts of the server use the tick time.
- Markdown and JSON reports with the bot count where MSPT went over 50 ms, a row per sample (with spark columns), a table of the bots and hints that link to the optimization guide.
- Cleanup of bot files, name cache entries, scoreboard entries, spawned mobs, drops and changed blocks, also after a crash.
- Safety: bots never in the server list ping or query, marked names, no networking, hard limits, automatic end, warnings for the console and operators.
- Clean refusal with an explanation on Folia and Spigot.

[1.0.0]: https://github.com/Claniel/minecraft-server-stress-test/releases/tag/v1.0.0
