# MediciPlanner (মেডিসিপ্ল্যানার)

A Bengali-first, offline-first Android app for managing prescriptions and medicine reminders for a family. Built with Kotlin and Jetpack Compose.

## Status

- Local build only. Not published on the Play Store; installed from a debug/shared APK.
- Developed and tested by one person. There are no external users and no external feedback yet.
- Verified on a real phone during development (alarm and notification flows). Newer work (multi-patient UI, as-needed medicines, stock shortfall) is covered by automated tests but has **not yet been verified on a device**.

## What works (implemented)

- **Prescriptions:** single-screen list form with several medicines per prescription, versioned edits (old versions stay as history), prescription photos and a photo per medicine.
- **Regular and as-needed medicines:** regular medicines have dose slots, interval, duration and stock; as-needed medicines are list-only (no alarms, no dose tracking).
- **Dosing:** per-slot food rule (before/after meal), fractional doses, interval options (daily, every N days, weekly, custom), total quantity needed and a stock-shortfall warning.
- **Reminders:** alarms with notifications, a "taken" action, stale-alarm cancellation on edit/delete, validation before a notification is shown, low-stock notification, and missed-dose handling with a reason (unavailable / forgot / skipped on purpose).
- **Follow-ups:** doctor visits and tests with reminders and drafts.
- **Home and Track:** slot-wise grouping, progress ring, per-day history with a slot filter.
- **Multi-patient profiles:** a default "নিজে" (self) profile, patient switcher, add and edit a patient, data scoped per patient (prescriptions, follow-ups, Home, Track, reminders), and the patient name added to notifications when more than one patient exists.
- **Settings:** themes, 12h/24h time, local backup and restore (`.zip`), Bengali digits and microcopy.
- **OCR (assistive):** on-device ML Kit text recognition, regex parsing and an editable review screen before anything is saved.

## Not implemented / not verified

- Cloud sync, Google sign-in and Drive backup (planned).
- Patient deletion, notification snooze, search, database encryption, taken-dose undo, and Track filters beyond the slot filter.
- English UI (the settings entry says "coming soon").
- **OCR accuracy has not been measured.** Handwritten prescriptions and Bengali digit glyphs are known weak spots, so the review screen is mandatory.
- Slot-group repeat alarms exist behind a feature flag that is **off by default**. They worked in a short real-device test, but long-idle (Doze/battery) behaviour is untested.
- There is no AI at runtime. OCR is on-device ML Kit plus regex. Firebase AI dependencies are declared in Gradle but unused.

## Tech stack

- Kotlin 2.2.10, Jetpack Compose (BOM 2024.09.00) with Material 3
- Room 2.7.0 (schema version 19, migrations tested), DataStore, Navigation Compose, Coil
- Google ML Kit Text Recognition 16.0.1 (on-device)
- Coroutines and StateFlow, MVVM
- minSdk 24, targetSdk 34, compileSdk 36, AGP 9.1.1

## Architecture

MVVM with Room as the single source of truth, all data local. Hierarchy: Prescription → Medicine → DoseSchedule → Reminder, plus standalone FollowUp. Data is scoped by `patientId`. Alarms use `AlarmManager` with `BroadcastReceiver`s.

## Build and test

Requires JDK 17+ and the Android SDK. Firebase config files are not included, so the build prints a warning and continues.

```
./gradlew assembleDebug
./gradlew :app:testDebugUnitTest
```

Tests are JUnit, Robolectric and Compose UI tests, with 321 test methods across 59 test files (static count). Full-suite results from a clean run are not recorded here yet.

## How it was built

Code was generated and iterated in Google AI Studio from specifications, designs and prompts written by the author, who also made the product and data-model decisions, ran manual QA rounds on real devices, and reviewed the generated code. The commit history before December 2026 reflects an export of that work.

## Roadmap

OCR accuracy measurement and parser improvements, Track filters, patient deletion, device verification of the multi-patient UI, and the Doze/battery test before enabling slot-group alarms.
