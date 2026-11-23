# Backend tests

Use JDK 17 and the committed Maven Wrapper (Maven 3.9.16). Run commands from
`backend/`; an application server and real Gemini credentials are not needed.
The first run needs access to Maven Central to download uncached build artifacts.

## Run the suite

Windows PowerShell:

```powershell
.\mvnw.cmd test
.\mvnw.cmd "-Dtest=LogServiceTest" test
```

macOS zsh/bash:

```bash
./mvnw test
./mvnw '-Dtest=LogServiceTest' test
```

The current complete suite contains 155 tests: 76 unit, 76 integration, and 3 E2E.
Expect zero failures, errors, or skipped tests and `BUILD SUCCESS`.
Windows runtime verification is recorded for this configuration; macOS commands
have been reviewed statically, not executed on macOS.

Surefire writes XML and text reports to `target/surefire-reports/`. To save test
console output alongside them, add `-Dmaven.test.redirectTestOutputToFile=true`.
The older `tests/test.sh` is a manual HTTP smoke script for a running application,
not this isolated test workflow.

## Isolation and Maven properties

Surefire loads only `src/test/resources/application.properties`, activates the
`test` Spring profile, and fixes the datasource to `jdbc:h2:mem:caljoy_tests` in
one reused test JVM. Hibernate uses `create-drop` on that in-memory database;
SQL initialization is disabled. Tests do not use `data/calojoy.mv.db`, production
Spring configuration, PostgreSQL, or local SQL seeds. The three E2E tests replace
`FoodAiService` with a Mockito bean and verify no interactions with it.

`test` is a Spring profile marker, not a Maven profile or a new profile file.
For compatibility, `test -Dspring.profiles.active=local` still runs with the
isolated test configuration. Surefire does not promote arbitrary Maven `-D`
properties into the test JVM; `-Dtest=...` still controls test selection. If a
future test needs an application system property, configure it explicitly in
Surefire rather than relying on automatic promotion.

## Environment assumptions

Surefire excludes the listed configuration/datasource environment variables,
`SPRING_APPLICATION_JSON`, AI key variables, and `JAVA_TOOL_OPTIONS`,
`JDK_JAVA_OPTIONS`, and `_JAVA_OPTIONS` from its child JVM. Its exclusion list
matches exact, case-sensitive names; it does not filter all `SPRING_*`, `DB_*`,
or `DATABASE_*` variables. Standard datasource/config properties are also pinned
as test system properties. `DB_*`, `DATABASE_*`, and `PG_*` are not referenced by
the selected test configuration.

Use a clean development shell if other Spring, database, or JVM configuration is
exported, including differently cased names or alternate datasource/JPA options.
Unset those variables before starting Maven. JVM option variables can affect
Maven itself before Surefire can exclude them; `MAVEN_OPTS` and custom Maven
settings also remain developer-controlled. Do not add custom `argLine` agents,
test property overrides, or alternate datasource settings to this workflow.
This configuration is test isolation for the documented commands, not a sandbox
against arbitrary build or environment customization.

## Future JaCoCo

No JaCoCo plugin is configured. The empty POM `argLine` property and Surefire's
`@{argLine} -Duser.timezone=Australia/Sydney` preserve late evaluation: a future
JaCoCo `prepare-agent` can populate the standard `argLine` property without losing
its agent arguments. With no agent configured, the property is empty and the test
JVM still starts. Revalidate coverage separately when JaCoCo is introduced; do not
replace this expression with a fixed JVM argument string.
