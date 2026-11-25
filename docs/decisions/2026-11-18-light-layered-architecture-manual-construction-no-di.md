# 2026-11-18 — Light layered architecture, manual construction (no DI)

**Status:** Active

**Decision:** The app uses a light layered architecture: Compose UI
observes ViewModel state, small repository classes hide Room and the
network stack. No domain/use-case layer until complexity demands it.
Dependencies are constructed manually (app-level container / constructor
defaults); no DI framework.

**Alternatives considered (architecture):** plain Compose state +
ViewModel without repositories — storage/network/AI would blur by
Milestone 3 and testing suffers; full Clean Architecture — premature
interfaces and mapping for MVP scope.

**Alternatives considered (DI):** Hilt — compile-time checked but adds
KSP/generated code and learning curve; Koin — lighter, still a runtime
framework. Manual construction is transparent and sufficient for the
handful of objects this app creates; tests can substitute fakes.

**Consequences:** Screens never touch Room or the HTTP client directly.
If the object graph grows, Hilt can be adopted later without changing
the layer boundaries.
