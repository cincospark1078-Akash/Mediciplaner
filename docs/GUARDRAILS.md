# Locked guardrails

Do not change these unless the change is the stated purpose of the task and the pull request says so.

| Area | Files / identifiers |
|---|---|
| Theme colours | `core/theme/Color.kt` constants, including `MalePrimary = 0xFF8BB8D6` |
| Glass and depth tokens | `GlassSurfaceTokens.kt`, `GlassDepthTokens.kt`, `MediciTheme.kt` |
| UI test tags | Existing `testTag` identifiers in Compose screens |
| Tests | `SmartPersonalizationTest` and `TrackCompactViewportUiTest` must pass unmodified |

## Current baseline

The locked state is `main` as it includes commit `cafa2cd` (semantic error and dark slot colour tokens,
higher-contrast foreground accents, new theme preview swatches). `MalePrimary` was not changed by it.

## Dose and stock rule

A reminder becomes `TAKEN` only through `PrescriptionDao.takeDose`, and is reverted only through
`PrescriptionDao.undoTakenDose`, so status and stock always change together.

## Merge rule

All four unit test shards must pass before a merge.
