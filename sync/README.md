# Module :sync

**Purpose:** Implements `SyncManager` from `:data` and schedules a `WorkManager` job.
`SyncWorker` collects the `Syncable` repository implementation in `:data`, which pushes then pulls.

## Key APIs

| API | What it does |
|---|---|
| `SyncManagerImpl` | Implements `SyncManager`; `isSyncing` reads WorkManager's work-info flow, `requestSync()` calls `Sync.initialize()` |
| `Sync.initialize()` | `enqueueUniqueWork(SYNC_WORK_NAME, ExistingWorkPolicy.KEEP, ...)` |
| `SyncWorker` | `@HiltWorker` + `@AssistedInject` (WorkManager supplies `Context`/`WorkerParameters`, not the graph); runs on `@IoDispatcher`, requests foreground execution; allows three retries after the initial attempt via `Result.retry()` |
| `DelegatingWorker` | WorkManager-created proxy that obtains `HiltWorkerFactory` through an entry point and forwards work/foreground calls to its injected delegate |

```kotlin
// sync/src/main/kotlin/dev/atick/sync/worker/SyncWorker.kt
val SyncConstraints
    get() = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()
```

## Gotchas

- `ExistingWorkPolicy.KEEP` ignores a request while matching unfinished work exists. It does not
  schedule another pass for writes made after the repository's pending snapshot.
- No custom backoff is set: the three retry delays nominally start at 30, 60, and 120 seconds.
  Constraints/system scheduling can delay execution. `isSyncing` is true only for RUNNING work.
- The worker catches `Exception`, including cancellation; it does not explicitly rethrow
  cancellation. See [progress, retries, and errors](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/data.md#progress-retries-and-errors).
- Sync runs as a `dataSync` foreground service. The type is set in two places that must match: this
  module's manifest and the runtime `ForegroundInfo`. Foreground execution is best effort: if the
  system refuses it, sync continues without it. Google Play asks apps that target Android 14+ to
  declare their foreground service types in Play Console; see [foreground diagnostics](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/troubleshooting.md#sync).
- The only configured work constraint is `NetworkType.CONNECTED`. There is no battery/storage/idle constraint.
- The actual push-then-pull sync algorithm lives in the repository bound to `Syncable` in `:data`
  (currently `HomeRepositoryImpl`), not here — this module schedules work, collects progress and
  manages worker retries. To sync your own repository, change `bindSyncable` in `RepositoryModule`.

## Related Documentation

- [Data Layer](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/data.md) — the sync algorithm this worker calls, with a sequence diagram
- [Troubleshooting](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/troubleshooting.md#sync) — sync-not-running, retry failures, notification permissions
- [Firebase Setup](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/firebase.md) — Firestore setup this sync target depends on
