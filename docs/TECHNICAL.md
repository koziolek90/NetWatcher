# NetWatcher: technical notes

A native Android app (Kotlin, Jetpack Compose, Material 3) that periodically measures **cellular**
data usage and notifies you when the amount transferred within a sliding time window crosses a
threshold.

Defaults: sample every **5 min**, alert at **50 MB** within **10 min**, then a **30 min** cooldown
between alerts.

It has no foreground service, alarms, wake locks of its own, broadcast receivers or network
callbacks. All scheduling goes through WorkManager.

---

## Setup and build

Requirements:

- Android Studio (current stable) or JDK 17+. The Gradle daemon JVM is pinned to 25 via
  `gradle/gradle-daemon-jvm.properties`, and the JBR bundled with Android Studio works.
- Android SDK with platform `android-37.2`. AGP downloads it automatically if its license is
  accepted.

```bash
./gradlew assembleDebug                 # build the APK
./gradlew test                          # JVM unit tests + Robolectric tests
./gradlew lint                          # Android lint
./gradlew connectedDebugAndroidTest     # instrumented tests (needs a device/emulator)
```

If you build from a terminal without a system JDK, point `JAVA_HOME` at Android Studio's JBR:

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
```

### Build setup

- All versions live in `gradle/libs.versions.toml`. They were checked against Google Maven / Maven
  Central on 2026‑12‑14 and are the latest stable releases at that time. The catalog has: AGP 9.5.3,
  Kotlin 2.5.0, KSP 2.3.15, Compose BOM 2026.12.00, WorkManager 2.12.0, Room 2.8.5, DataStore 1.3.0,
  Hilt 2.61 / AndroidX Hilt 1.4.0, Navigation 2.10.2, Coroutines 1.11.0, Turbine 1.2.1 and
  Robolectric 4.18.1. The Gradle wrapper is 9.9.4.
- AGP 9 **built-in Kotlin** is used, so there is no `kotlin-android` plugin. Declaring the Compose
  compiler plugin at the catalog's Kotlin version aligns the Kotlin Gradle plugin to 2.5.0, as AGP's
  docs describe.
- Hilt 2.61's annotation processor bundles a `kotlin-metadata-jvm` that can only read metadata up
  to Kotlin 2.4. The build adds `kotlin-metadata-jvm` at the Kotlin version to the KSP classpath.
  Drop that line once Hilt ships a newer one.
- This is a single module, so there are no convention plugins.
- `src/sharedTest/kotlin` holds the DAO, scheduler and worker tests. They are compiled into both
  `test` (Robolectric, runs in `./gradlew test`) and `androidTest` (device).

### Release build and signing

`./gradlew assembleRelease` signs the APK when `keystore.properties` exists in the project root
(gitignored). It must define `storeFile`, `storePassword`, `keyAlias` and `keyPassword`. Without
it, the release APK is built unsigned. Keep the keystore backed up: updates to an installed app must
be signed with the same key. The published APK lives in `apk/`; bump `versionCode`/`versionName`
before building a new one.

## Project layout

```
app/src/main/java/pl/kozaps/netwatcher/
├── NetWatcherApp.kt            Application, Hilt WorkerFactory, notification channel
├── MainActivity.kt             single activity, edge-to-edge Compose
├── di/AppModule.kt             Room, DataStore, WorkManager, Clock, interface bindings
├── monitor/
│   ├── domain/                 pure Kotlin: UsageDelta, WindowEvaluator, AlertPolicy, Clock, units
│   ├── sampling/               CellularCounter, WifiStateProvider, SamplingScheduler, SampleProcessor
│   ├── worker/SampleWorker.kt  CoroutineWorker (Hilt)
│   └── MonitoringController.kt start/stop/apply settings
├── data/db/                    Room entities, MonitorDao, NetWatcherDatabase
├── data/settings/              DataStore-backed SettingsRepository
├── notify/AlertNotifier.kt     channel and NotificationCompat alert
└── ui/                         Status, Settings, History screens + ViewModels, theme
app/src/test/                   domain, settings and form-validation unit tests
app/src/sharedTest/             DAO, scheduler and worker tests (JVM + device)
app/schemas/                    exported Room schema
```

## How sampling works

### Chain plus safety net

`SamplingScheduler` owns two unique works. Both run the same `SampleWorker`:

| Unique name           | Type                  | Policy                                              | Purpose |
|-----------------------|-----------------------|-----------------------------------------------------|---------|
| `sampling-chain`      | `OneTimeWorkRequest`, `initialDelay = interval` | `REPLACE` on start and when each run enqueues the next | the regular cadence (default every 5 min) |
| `sampling-safety-net` | `PeriodicWorkRequest`, 15 min (the WorkManager minimum) | `KEEP` | samples too, then restarts the chain **only if it was dropped** (`ExistingWorkPolicy.KEEP` on the chain) |

- **Start** stores a fresh counter baseline (so traffic from while monitoring was off is not counted
  in the first window), then enqueues both works. **Stop** calls `cancelUniqueWork` for both names.
- WorkManager persists both works and reschedules them after a reboot by itself, so the app has no
  `BOOT_COMPLETED` receiver.
- Constraints: no network constraint. Optionally `setRequiresBatteryNotLow(true)` ("Pause when
  battery is low" in Settings). Changing interval or constraints restarts both works.

### One run of `SampleWorker`

1. Read `TrafficStats.getMobileRxBytes() + getMobileTxBytes()`. If either returns
   `TrafficStats.UNSUPPORTED` (-1), mark the counter unavailable, skip evaluation, and continue the
   chain. The Status screen then shows a warning.
2. Read the previous counter value and its timestamp from the single-row `monitor_state` table.
3. `UsageDelta`: `current - previous`. If `current < previous`, the counter was reset (reboot), so
   the delta is `current`. The result is never negative. A zero delta less than 30 s after the
   previous sample counts as a duplicate run, and nothing is written.
4. Insert a `SampleEntity`. Whether Wi-Fi was the active network comes from a one-shot
   `ConnectivityManager.getNetworkCapabilities(activeNetwork)` call and is informational only.
5. Load the samples in the last `windowMinutes` and sum them with `WindowEvaluator`.
6. If the sum is at or above the threshold, notifications are enabled in Settings, and
   `AlertPolicy` reports no cooldown (30 min after the last alert), insert an `AlertEntity` and post
   a notification. The notification states the MB in the window and whether Wi-Fi was active.
7. Delete samples and alerts older than 7 days, at most once per day.
8. Enqueue the next chain link (`REPLACE`, delay = interval). A safety-net run instead calls
   `ensureChain` (`KEEP`).
9. Return `success()`. Recoverable errors (I/O, SQLite) return `retry()` with exponential backoff
   (30 s base) for up to 3 attempts. The retried attempt continues the chain, so it is not forked.
   Anything else returns `failure()`, but the `finally` block still enqueues the next link. If Stop
   landed during the run (`isStopped` or monitoring disabled), nothing is enqueued.

Steps 2–7 run inside one Room transaction, behind a process-wide `Mutex`. If the chain and the
safety net run at the same moment, they are serialised: the second run sees the updated baseline,
so it cannot double-count a delta or raise a second alert. The alert row is committed before the
notification is posted.

**Energy:** a run is one counter read, one connectivity query, and one small transaction (one
insert, one indexed range query, two upserts). That takes a few milliseconds of CPU. The app holds
no wake locks itself; JobScheduler holds the job's wake lock only while the job runs.

## Why sampling is not real-time

The app only learns about traffic when a worker runs. A burst is detected at the next run after it
happens, which is up to `interval` minutes later, and possibly much later in Doze (see below). No
long-running process or callback is used to watch traffic continuously, by design. In exchange, the
app has close to zero battery cost while idle.

## Battery behaviour and Doze limitations

- WorkManager runs on JobScheduler. In **Doze**, jobs are deferred to maintenance windows, which
  start roughly every 15 min and grow to hours the longer the device stays idle. App Standby Buckets
  (rare/restricted apps) further limit how often jobs run. So a 5‑minute interval can stretch to
  30–60+ minutes while the phone sits unused. While you use the phone, which is when most cellular
  traffic happens, runs keep close to the interval.
- Short intervals (< 5 min) wake the CPU more often. Settings shows a warning for them.
- "Pause when battery is low" adds `requiresBatteryNotLow`, so sampling stops while the battery is
  low. Traffic from that period is counted in the first sample after the pause.
- The app does **not** request a battery-optimisation exemption.

## Permissions

| Permission | Why |
|------------|-----|
| `ACCESS_NETWORK_STATE` | One-shot check of whether Wi-Fi is the active network, shown in the notification and History. It is informational only and does not affect measurement. |
| `POST_NOTIFICATIONS` | Runtime permission on Android 13+, requested when you turn monitoring on. If you deny it, monitoring still runs, alerts are still saved to History, and Status shows a banner with a shortcut to the notification settings. |
| `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED` (merged from WorkManager) | Used internally by WorkManager to run jobs and reschedule them after reboot. The app's own code uses neither. |

`FOREGROUND_SERVICE` and `SystemForegroundService`, which WorkManager's library manifest adds, are
removed with `tools:node="remove"`. The app declares no service of its own.

## Known limitations

- **Device-wide counters.** `TrafficStats.getMobile*Bytes()` counts all apps (and the OS). There is
  no per-app attribution.
- **Tethering / hotspot** traffic counts as cellular on many devices.
- **Unsupported devices.** Some devices or emulators return `UNSUPPORTED`. The app then cannot
  measure anything and says so.
- **Interval stretching.** In Doze or App Standby, sampling runs much less often (see above).
- **Delayed deltas.** A delta covers the time since the previous sample but is stamped with the
  current sample's time. If a run is delayed by Doze for an hour, all traffic from that hour counts
  as being inside the current window. That can produce an alert for traffic that was actually spread
  out. The notification shows the window total, not a rate.
- **Reboots.** After a reboot the counter restarts at 0. The first delta is the traffic since boot,
  which can likewise land in one window.
- **Units.** MB means decimal megabytes (1 MB = 1,000,000 bytes).
- **Retention.** Samples and alerts are kept for 7 days. History shows only that period.

## Tests

| Suite | Where | Covers |
|-------|-------|--------|
| `UsageDeltaTest` | `test` | normal increase, reset (`current < previous`), equal values, large values, never negative |
| `WindowEvaluatorTest` | `test` | sum inside window, outside samples ignored, exact threshold, empty list, unsorted input |
| `AlertPolicyTest` | `test` | cooldown active/expired with a fake `Clock` |
| `SettingsRepositoryTest` | `test` | defaults, clamping, updates (Turbine) |
| `SettingsUiStateTest` | `test` | form validation, battery warning |
| `MonitorDaoTest` | `sharedTest` | in-memory Room: insert, window query, retention, state row |
| `SamplingSchedulerTest` | `sharedTest` | unique names, REPLACE for the chain, KEEP for the safety net, 15‑min period, constraints, stop |
| `SampleWorkerTest` | `sharedTest` | `TestListenableWorkerBuilder` runs: next link enqueued with the configured delay; idempotent duplicate runs; alerts only over threshold and outside cooldown; notifications-off; counter unavailable; failure/retry paths; stop mid-run; retention; plus an end-to-end `TestDriver` run of the chain through WorkManager |
