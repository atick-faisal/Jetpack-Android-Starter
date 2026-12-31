# Module :data

**Purpose:** Repository implementations that sit between ViewModels and storage/auth sources:
Room, JSON DataStore, Firebase Auth and Firestore, with an optional REST source available for
extensions. Observable data uses `Flow`; one-time operations return `Result<T>`.

## Key APIs

| API | What it does |
|---|---|
| `AuthRepository` / `AuthRepositoryImpl` | Saved-credential, email/password and Google authentication; successful auth updates local profile preferences |
| `ProfileRepositoryImpl`, `SettingsRepositoryImpl` | Local-only repos — DataStore (+ Firebase Auth for sign-out), no Room, no sync |
| `SyncManager`, `Syncable`, `SyncProgress` (`utils/SyncUtils.kt`) | Scheduler interface (`SyncManager`), contract for a synced repository (`Syncable`), and progress model; `:sync` implements the manager |
| `RepositoryModule` | One `@Binds` per repository, `@Singleton`; `bindSyncable` selects the repository `:sync` collects |

The current synced repository, `HomeRepository`, is demo code. It shows a local-first repository:
screens read only Room, and Firestore is only a sync target.

Interface excerpt; KDoc is omitted.

```kotlin
// data/src/main/kotlin/dev/atick/data/utils/SyncUtils.kt
interface Syncable {
    suspend fun sync(): Flow<SyncProgress>
}
```

## Gotchas

- `sync()` should return a cold progress flow, as the current implementation does: collection
  executes the push/pull, and calling the suspend method alone does not. `SyncWorker` in `:sync`
  collects it.
- A synced write updates Room before requesting work. Local persistence/requesting work can fail;
  a successful Result does not acknowledge remote delivery. A failed enqueue can leave a local
  change committed. See [repository behavior](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/data.md#repository-pattern).
- Sync takes one pending snapshot, then pushes and pulls. It does not protect concurrent edits or
  guarantee a follow-up pass after a dropped request. See [delivery limitations](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/data.md#delivery-and-conflict-limitations).

## Related Documentation

- [Data Layer](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/data.md) — the full repository pattern, `suspendRunCatching` → `Result`, and the two-way sync algorithm
- [Guide](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/guide.md) — how to add a feature, including its repository
- [Two-way sync](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/data.md#two-way-sync), [Room persistence](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/data.md#room-persistence-and-schema-changes), [Data source choices](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/data.md#data-sources)
