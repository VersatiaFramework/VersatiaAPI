# Build configuration

VersatiaAPI is a multi-module Gradle build. This document explains the non-obvious parts of the
build scripts and what each module exports to projects that depend on it.

## Modules

| Module | Artifact                                             | Purpose                                              |
|--------|------------------------------------------------------|------------------------------------------------------|
| `api`  | `dev.versatia:VersatiaAPI`       | public API, helpers, annotations; on the server      |
| `ksp`  | `dev.versatia:VersatiaAPI-ksp`   | KSP processor generating descriptors; compile time   |
| `catalog` | `dev.versatia:VersatiaCatalog` | Gradle version catalog shared by every Versatia build |

The root project only declares the Kotlin plugin (`apply false`) and the shared repositories
(`dependencyResolutionManagement` in `settings.gradle.kts`). The framework version is
`versatiaVersion` in `gradle.properties`; every third-party version (Kotlin, KSP, KotlinPoet,
kctfork, Paper API, CommandAPI, SnakeYAML, kotlinx.coroutines) lives in `gradle/libs.versions.toml`,
which this build uses as its own `libs` catalog.

## `catalog`: the shared version catalog

The `catalog` module applies `version-catalog` and publishes `gradle/libs.versions.toml` as
`VersatiaCatalog`, adding the version `versatia` (= `versatiaVersion`) and the libraries
`versatia-api`, `versatia-ksp`, `versatia-starter` and `versatia-database`. The other repositories
import it in `settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    versionCatalogs {
        create("libs") {
            from("dev.versatia:VersatiaCatalog:${providers.gradleProperty("versatiaVersion").get()}")
        }
    }
}
```

and write `alias(libs.plugins.kotlin.jvm)`, `alias(libs.plugins.ksp)`, `libs.paper.api`,
`libs.versatia.starter` and so on. A version bump is one edit in `libs.versions.toml` plus
`./gradlew publishToMavenLocal` here. VersatiaModule-Database is the exception: it builds without
any Versatia artifact, so it keeps literal versions equal to the catalog's.

`archivesName` and the publication `artifactId` are set explicitly, so the artifacts keep their
names even though the Gradle project names are `api` and `ksp`. Gradle derives the coordinates of
the `ksp -> api` project dependency from `api`'s publication, so the published `ksp` POM points at
`VersatiaAPI`.

## Toolchain

- Paper 26.3 requires Java 25, so both modules target JVM 25. Any JDK 25 or newer can compile
  the project; no Gradle toolchain download is configured.
- Gradle comes from the wrapper (`gradlew`), so nothing has to be installed globally.
- Each binary is published with a sources JAR (see [Publishing](#publishing)).
- Neither module runs in explicit API mode: declarations rely on the default visibility and on
  inferred return types, see [api.md](api.md). Almost everything in `ksp` is `internal`; it is a
  tool, not an API.

## `api`: exported dependencies

The `java-library` plugin provides dependency scopes that control what consumers see:

| Scope            | Own compile classpath | Consumer compile classpath | Consumer runtime classpath |
|------------------|-----------------------|----------------------------|----------------------------|
| `compileOnlyApi` | yes                   | yes                        | no                         |
| `api`            | yes                   | yes                        | yes                        |
| `implementation` | yes                   | no                         | yes                        |
| `compileOnly`    | yes                   | no                         | no                         |

- `paper-api` is `compileOnlyApi`. Consumers compile against it, but it is never part of a
  runtime classpath, because the server provides it.
- `kotlin-stdlib` and `kotlin-reflect` are `api`. Consumers get them on both classpaths; the
  versions are aligned with the Kotlin Gradle plugin version through the Kotlin BOM constraints
  that the plugin adds. `kotlin-reflect` is required by the `util.reflect` package. On the server
  both come from VersatiaCore, which lists them under `libraries:`; a plugin must not list them
  itself, or it exchanges Kotlin classes with VersatiaCore across two copies; see
  [api.md](api.md#runtime-requirement).
- `kotlinx-coroutines-core` is `api` as well, with a **strict** version (`strictly`, the catalog's
  `coroutines`), and a constraint pins `kotlinx-coroutines-core-jvm` the same way. The `task`
  package exposes `kotlinx.coroutines` types (`CoroutineScope`, `StateFlow`, `Job`), and its inline
  functions compile references to kotlinx internals into the plugin, so a plugin must compile
  against exactly the version it runs with: a dependency asking for another version fails the
  build instead of being resolved upwards. On the server the classes come from VersatiaCore, which
  lists `kotlinx-coroutines-core-jvm` at the same catalog version under `libraries:` (Paper's
  resolver reads POMs only, so the JVM artifact is named rather than the multiplatform one). It is
  the only plugin that lists it: a plugin or module listing or shading `kotlinx-coroutines`, or a
  library such as MCCoroutine, brings a second copy and fails with a `LinkageError` or a
  `ClassCastException`. Bumping `coroutines` therefore needs a new VersatiaCore.

Anything the public API exposes in signatures must be `api` or `compileOnlyApi`. Internal
dependencies stay `implementation`.

Gradle does not export repositories. A consumer must still declare the Paper repository to resolve
the exported `paper-api`.

## `ksp`: processor dependencies

`symbol-processing-api`, `kotlinpoet` and `kotlinpoet-ksp` are `implementation` dependencies.
A plugin adds the module with the `ksp(...)` configuration, so these libraries end up on the
plugin's annotation-processing classpath only and never near the server. `ksp` depends on `api`
for the annotation names and the descriptor model it generates code against.

KSP has its own version line (`2.3.x`) that is decoupled from the Kotlin version. The processor is
compiled against `symbol-processing-api` only; the Kotlin compiler the plugin author uses provides
the implementation.

## Tests

Both modules use `kotlin("test")`, which resolves to `kotlin-test-junit5` because `tasks.test`
uses `useJUnitPlatform()`. `junit-platform-launcher` is declared as `testRuntimeOnly`; Gradle 9 no
longer adds it automatically.

- `api`: `kotlinx-coroutines-test` (catalog `kotlinx-coroutines-test`, the same `coroutines`
  version) runs the `task` helpers in virtual time. `paper-api` is added as `testImplementation`
  so tests can use `YamlConfiguration` and other server-independent Bukkit classes at runtime. It stays `compileOnlyApi` for consumers, so a
  plugin's own unit tests compile against it but fail with `NoClassDefFoundError` until the plugin
  build adds `testImplementation("io.papermc.paper:paper-api:...")` as well.
- `ksp`: `dev.zacsweers.kctfork:ksp` (a maintained fork of `kotlin-compile-testing`) compiles
  sample plugin sources with the processor in-process and exposes the generated files and the
  compiled classes. Its API is marked `@ExperimentalCompilerApi`, hence the `@OptIn` on the test
  class. kctfork is built against exact Kotlin and KSP versions; when bumping Kotlin, pick the
  kctfork release that matches (its POM lists `kotlin-compiler-embeddable` and
  `symbol-processing-api`).

Run them with `./gradlew test`; `./gradlew build` runs them as well.

## Publishing

All three modules apply [gradle-maven-publish-plugin](https://vanniktech.github.io/gradle-maven-publish-plugin/)
(`com.vanniktech.maven.publish`). `api` and `ksp` each have a single `maven` publication: POM,
Gradle Module Metadata (`.module`), binary, sources and javadoc JARs; `catalog` publishes the TOML
file. The javadoc JAR is empty: Maven Central requires one, and the documentation is on
versatia.dev. The POM metadata Central requires of every artifact (license, developer, SCM) is in
the root build script, name and description in each module's.

Gradle consumers read the `.module` file, which keeps the `compileOnlyApi` / `api` distinction
exactly. Maven consumers read the POM, where both appear with `compile` scope.

For development, publish to the local Maven repository:

```bash
./gradlew publishToMavenLocal
```

Artifacts land in `~/.m2/repository/dev/versatia/VersatiaAPI/<version>/` and
`.../VersatiaAPI-ksp/<version>/`.

A snapshot goes to Maven Central's snapshot repository
(`https://central.sonatype.com/repository/maven-snapshots/`), for which the namespace
`dev.versatia` has snapshots enabled:

```bash
./gradlew publishToMavenCentral -PversatiaVersion=0.0.1-SNAPSHOT
```

It needs a Central Portal user token as `mavenCentralUsername` and `mavenCentralPassword` in
`~/.gradle/gradle.properties`, never in a repository. A snapshot is public, can be published again
over itself and is deleted after 90 days.

Every publication is signed when a GPG key is configured (`signing.keyId`, `signing.password` and
`signing.secretKeyRingFile` in `~/.gradle/gradle.properties`); without one, as in CI, publications
stay unsigned. Maven Central requires the signatures of a release and checks them against the public
key on keyserver.ubuntu.com, so the signing key is a primary key without signing subkeys. A released
version can never be changed or removed.

A release is uploaded with a version without `-SNAPSHOT` and waits in the Central Portal under
*Deployments*, which validates it, until it is published or dropped there; the build does not wait
for the validation. The plugin's documentation asks for no configuration cache here
(Gradle issue 22779):

```bash
./gradlew publishToMavenCentral -PversatiaVersion=<version> --no-configuration-cache
```

## Configuration cache

`org.gradle.configuration-cache=true` is enabled in `gradle.properties`. The build scripts contain
no custom tasks, so there are no special rules to follow today. If tasks are added, read values
through providers and never capture script-level fields inside task lambdas.
