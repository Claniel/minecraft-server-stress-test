# Contributing

Thanks for helping! Bug reports, test results from your server, ideas and pull requests are all welcome.

## Reporting a bug

Open an issue with:

- the server software and version (`/version`),
- the command you ran,
- the report from `plugins/ServerStressTest/reports/` (the `.md` file is enough),
- any errors from the console.

## Making a change

1. Fork the repository and create a branch.
2. Build and run the unit tests: `./gradlew build` (Java 25, about 4 GB of free memory the first time).
   Without the server internals, for a quick check: `./gradlew -PskipNms :plugin:test`.
3. Open a pull request. CI builds the plugin and runs it on real Paper, Purpur and Folia servers with real bots.

### Where things are

| Folder | What is there |
|---|---|
| `bridge/` | The small interface between the plugin and the server internals |
| `nms/shared/` | The bot code that uses server internals, shared by all versions |
| `nms/v1_21_11/`, `nms/v26_3/` | The few lines that differ per Minecraft version |
| `plugin/` | Everything else: commands, profiles, movement, metrics, report, cleanup |
| `tests/integration/` | The real server test that CI runs |

### Rules for the plugin

These are part of what the plugin promises, so pull requests must keep them:

- Bots never appear in the server list ping or the query protocol.
- Bot names keep the `Bot_` prefix; only the base after it can be configured.
- No networking: bots never get a socket, and the plugin never opens connections.
- The hard limits (500 bots, 2 hours) cannot be raised by the config.
- Every test stops by itself.

### Adding a Minecraft version

1. Add a module `nms/v<version>` like the others, with the dev bundle in `gradle.properties`.
2. Write its `Compat` and `ConnectionBase` (look at the differences between the existing two).
3. Add it to `settings.gradle.kts`, `plugin/build.gradle.kts`, `Platform.java` and the CI matrix.

## Style

Plain, friendly English in code comments, messages and docs. No long dashes.
