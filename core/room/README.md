# Module :core:room

**Purpose:** The app's Room database and the data source that exposes it to `:data`. Screens observe
this storage through a repository, and sync uses the metadata stored with each row to find pending
changes.

## Key APIs

| API | What it does |
|---|---|
| `JetpackDatabase` | The Room database. Register each entity here and expose its DAO |
| `DatabaseModule`, `DaoModule` | Provide the database and its DAOs as singletons |
| `LocalDataSource` / `LocalDataSourceImpl` | Wraps the DAO on `@IoDispatcher`, behind the interface consumed by `:data` |
| `SyncAction` | The pending push operation of a row: `NONE`, `UPSERT` or `DELETE` |

The current entity and DAO, `JetpackEntity` and `JetpackDao`, are demo code. They show a synced
entity: its metadata fields, a soft delete, the pending-changes query and the pull cursor. To store
your own type, follow [Room persistence and schema changes](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/data.md#room-persistence-and-schema-changes).

## Gotchas

- A soft delete hides a row from lists but keeps it locally, also after the remote deletion is
  acknowledged. No automatic cleanup is implemented; remote hard deletes do not remove other
  devices' existing local rows through the incremental pull.
- `lastUpdated` and `lastSynced` are device-clock milliseconds used in pending-change detection;
  both are transmitted to/from Firestore. `serverUpdatedAtNanos` is the server write timestamp
  used by the pull cursor. See [metadata and algorithm](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/data.md#algorithm-and-metadata).
- The pull cursor includes soft-deleted rows because their server timestamps are already stored.
  It is a timestamp-only cursor, with interruption/tie limitations described in the guide.
- Version 2 has no registered migration from version 1 and uses destructive fallback. Upgrades can
  erase unsent local changes. Same-version schema-integrity errors are a different failure path;
  see [schema changes](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/data.md#room-persistence-and-schema-changes).

## Related Documentation

- [Data Layer](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/data.md) — the repositories that read and write through this module
- [Two-way sync](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/data.md#two-way-sync) — how pending rows are pushed and remote changes pulled
