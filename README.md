# archmap

`archmap` inspects a Kotlin/Java repository (including Android Gradle projects) and writes an
`architecture.json` diagram plus a static HTML report. The diagram carries type/edge data,
pattern evidence, coverage ingest (JaCoCo/Kover XML), and a precomputed ELK layered layout
(node positions, container sizes, edge routes).

## Runtime prerequisite

- **JDK 17 or newer** (`java` on `PATH`, or `JAVA_HOME` pointing to a JDK 17+ installation).
- No other runtime is bundled.

## Install from source

```sh
./gradlew installDist
```

This produces `build/install/archmap/` with `bin/archmap` (Unix) and `bin/archmap.bat` (Windows),
and the application jars in `lib/`.

## Install from a release

Download `archmap-<version>.zip` (or `.tar`) from the
[GitHub Releases](https://github.com/code-absolute/archmap/releases) page, unpack it, and run
`bin/archmap` (Unix) or `bin/archmap.bat` (Windows) from the unpacked directory.

## Usage

```sh
bin/archmap [REPO] --out <output-dir> [--config <path>] [--coverage <xml> ...] [--open]
```

- `REPO` defaults to the current directory.
- `--out` is the output directory (defaults to the current directory).
- `--config` loads a YAML config (for example `inputs.modelFile`, `inputs.modules`, layer overrides).
- `--coverage` adds JaCoCo/Kover XML report paths (repeatable).
- `--open` opens the generated HTML report.

The CLI prints the Gradle project model (for Gradle-based repos) and writes
`architecture.json` and `architecture.html`.

## Build outputs

- `installDist` → `build/install/archmap/`
- `distZip` → `build/distributions/archmap-<version>.zip`
- `distTar` → `build/distributions/archmap-<version>.tar`

## Version

The project version is `0.1.0` (see `build.gradle.kts`).
