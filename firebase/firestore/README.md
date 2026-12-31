# Module :firebase:firestore

**Purpose:** The remote side of two-way sync: read/write access to a per-user Firestore collection,
used by the synced repository in `:data`.

## Key APIs

| API | What it does |
|---|---|
| `FirebaseDataSource` / `FirebaseDataSourceImpl` | Pulls the documents written after a server timestamp, and creates, replaces or hard-deletes single documents. Its constants set the collection path |
| `FirebaseModule` | Provides the `FirebaseFirestore` instance |

The current remote model, `FirebaseJetpack`, is demo code, and so is the document shape that the
example security rules validate. It shows how a synced document carries its server write time:

```kotlin
// firebase/firestore/src/main/kotlin/dev/atick/firebase/firestore/model/FirebaseJetpack.kt
@get:ServerTimestamp
var serverUpdatedAt: Timestamp? = null
```

`serverUpdatedAtNanos()` in the same file converts that value to nanoseconds since the epoch, which
is the pull cursor `:data` stores.

## Gotchas

- Screens observe Room through a repository, which calls this source only during synchronization. No
  current screen queries Firestore directly.
- The upload mapping leaves `serverUpdatedAt` as `null`: Firestore substitutes its timestamp for a null
  `@ServerTimestamp` property, and that server clock — never `lastUpdated`, which belongs to the
  writing device — selects what a pull returns. See [metadata and algorithm](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/data.md#algorithm-and-metadata).
- `serverUpdatedAt` is not a constructor parameter, so `:data` never needs
  `com.google.firebase.Timestamp` on its compile classpath. This module declares the SDK with
  `implementation`, not `api`, and moving the property into the constructor would break that boundary.
- Change the remote model and the security rules together. Rule rejection fails the remote operation
  during sync; the worker logs errors and may retry. A successful local repository write does not
  establish remote acceptance.
- Pull uses default-source `get()` and a strict server-timestamp filter. Cached results do not
  establish server completeness; missing timestamp fields are excluded, and equal-timestamp
  interruption can skip records. Remote hard deletes supply no deletion feed. See
  [delivery limitations](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/data.md#delivery-and-conflict-limitations) and
  [upgrade requirements](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/firebase.md#existing-installs-and-documents).

## Related Documentation

- [Firestore Security Rules](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/firebase.md#firestore-security-rules) — example rules and how to adapt them to your own model
- [Two-way sync](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/data.md#two-way-sync) — the sync algorithm this module participates in
