# Application layer

Place app-level use cases and lifecycle coordination here as modules are extracted from `app/src/main`. Do not move current production Kotlin sources in bulk: first map call sites, dependency injection, navigation ownership, persistence and tests. The application layer owns job submission and presentation state, not media algorithms.
