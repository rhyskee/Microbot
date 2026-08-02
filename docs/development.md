# Development

Local setup, build commands, and script authoring entry points.

## Prerequisites
- JDK 17+ for development. The code targets Java 11 bytecode where RuneLite does.
- Git and the included Gradle wrapper (`./gradlew`); no system Gradle needed.
- IntelliJ IDEA is recommended. Open the root `build.gradle.kts` as a Gradle project.

## Project Layout
- Core plugin: `runelite-client/src/main/java/net/runelite/client/plugins/microbot`
- Helpers/utilities: `runelite-client/src/main/java/net/runelite/client/plugins/microbot/util`
- Queryable API: `runelite-client/src/main/java/net/runelite/client/plugins/microbot/api`
- Config UI: `runelite-client/src/main/java/net/runelite/client/plugins/microbot/ui/MicrobotConfigPanel`
- Runtime agent server: `runelite-client/src/main/java/net/runelite/client/plugins/microbot/agentserver`
- Composite build members: `cache`, `runelite-api`, `runelite-gradle-plugin`, `runelite-jshell`, and `:client`

## Build & Run
- Quick compile: `./gradlew :client:compileJava`
- Run client: `./gradlew :client:run`
- Full build, including included builds: `./gradlew buildAll`
- Clean everything: `./gradlew cleanAll`
- Unit tests: `./gradlew :client:runUnitTests`
- Live/integration tests: `./gradlew :client:runIntegrationTest` with a running client where required
- Shaded jar: `./gradlew :client:assemble`

## IDE Setup (IntelliJ)
1. Open the root `build.gradle.kts`.
2. Set Project SDK and Gradle JVM to JDK 17+.
3. Let IntelliJ import included builds.
4. Create a Gradle run configuration for `:client:run` when launching from the IDE.

## Developing Scripts
- Place new scripts inside the microbot plugin folder: `runelite-client/src/main/java/net/runelite/client/plugins/microbot`.
- Reusable helpers belong in `microbot/util`.
- Config UI goes in `microbot/ui/MicrobotConfigPanel`.
- Never instantiate caches or queryables directly. Use `Microbot.getRs2XxxCache().query()` or `.getStream()`.
- When a filter resolves live names or widget text, prefer the `*OnClientThread` terminal helpers.
- Use `runelite-client/src/main/java/net/runelite/client/plugins/microbot/AGENTS.md` for script/threading rules.
- Use `runelite-client/src/main/java/net/runelite/client/plugins/microbot/statemachine/AGENTS.md` for scripts with three or more phases.

## Guardrails
- Client-thread guardrail: `./gradlew :client:runUnitTests --tests net.runelite.client.plugins.microbot.threadsafety.ClientThreadGuardrailTest`
- Regenerate client-thread baseline only after reviewing the diff: `./gradlew :client:regenerateClientThreadGuardrailBaseline`
- Queryable terminal guardrail: `./gradlew :client:runUnitTests --tests net.runelite.client.plugins.microbot.threadsafety.QueryableTerminalGuardrailTest`
- Offline API lookup: `./microbot-cli ct <method>`

## Local Microbot-Hub Development

Point the client at a local [Microbot-Hub](https://github.com/chsami/Microbot-Hub) checkout instead of the published GitHub Pages manifest:

```bash
./gradlew :client:runDebug -Dmicrobot.pluginhub.dir=/path/to/Microbot-Hub
```

The Hub panel reads `plugins.json` from that directory and installs JARs from local paths such as `jars/<artifact>-<version>.jar` or a plugin's `build/libs/` output. You can also serve the same folder over HTTP:

```bash
./gradlew :client:runDebug -Dmicrobot.pluginhub.url=http://127.0.0.1:8080/
```

With the Agent Server enabled, hub plugin sources can be hot-deployed without rebuilding the client:

```bash
curl -sS -X POST -H "X-Agent-Token: $(cat ~/.microbot/agent-token)" \
  -H 'Content-Type: application/json' \
  -d '{"internalName":"MyPlugin"}' \
  http://127.0.0.1:8081/scripts/deploy/hub

# After editing sources in the local hub checkout:
curl -sS -X POST -H "X-Agent-Token: $(cat ~/.microbot/agent-token)" \
  -H 'Content-Type: application/json' \
  -d '{"name":"MyPlugin"}' \
  http://127.0.0.1:8081/scripts/deploy/hub/reload
```

| Property / env | Purpose |
|----------------|---------|
| `-Dmicrobot.pluginhub.dir` / `MICROBOT_PLUGINHUB_DIR` | Local hub checkout root (reads `plugins.json` from disk) |
| `-Dmicrobot.pluginhub.url` / `MICROBOT_PLUGINHUB_URL` | HTTP base URL for `plugins.json` and remote JARs |
| `-Dmicrobot.pluginhub.releases.url` | Override GitHub releases download base |

## Additional References
- Installation steps and launcher notes: `docs/installation.md`
- API guide and examples: `runelite-client/src/main/java/net/runelite/client/plugins/microbot/api`
- Example scripts: `runelite-client/src/main/java/net/runelite/client/plugins/microbot/example/`
