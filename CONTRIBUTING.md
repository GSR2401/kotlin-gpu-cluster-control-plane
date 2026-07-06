# Contributing

## Prerequisites

- JDK 21 (Temurin recommended)
- Gradle 8.14+
- Docker (optional, for container builds)

## Running locally

```bash
./scripts/run.sh        # compile and start on :8080
```

## Running tests

```bash
./scripts/test.sh       # runs all unit tests via Gradle
```

## Code style

- Kotlin standard library only — no third-party runtime dependencies
- All cluster mutations go through `ClusterService` and must be `@Synchronized`
- Return copies of internal state, never references

## Submitting changes

1. Fork the repo and create a branch from `main`
2. Make your changes and ensure `./scripts/test.sh` passes
3. Open a pull request — describe what changed and why

## Reporting bugs

Use the **Bug report** issue template and include reproduction steps, observed behaviour, and expected behaviour.
