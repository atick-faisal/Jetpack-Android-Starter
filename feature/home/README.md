# Module :feature:home

**Purpose:** Demo code. A small list and edit feature that shows the template's patterns working
together. It is a worked example, not part of the template: delete it once you have your own feature.

## Patterns it shows

| Pattern | Where | Documentation |
|---|---|---|
| Screen state with `UiState` and `StatefulComposable` | `HomeViewModel`, `HomeScreen` | [State Management](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/state-management.md) |
| Type-safe destinations and their entries | `HomeNavigation.kt` | [Defining a destination](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/navigation.md#defining-a-destination) |
| List and detail side by side on wide windows | `HomeNavigation.kt` | [Adaptive list-detail](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/navigation.md#adaptive-list-detail) |
| Passing a destination argument to a ViewModel | `ItemViewModel`, `ItemScreen` | [Passing arguments to ViewModels](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/navigation.md#passing-arguments-to-viewmodels) |
| Observing local storage while sync updates it | `HomeRepository` in `:data` | [Two-way sync](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/data.md#two-way-sync) |

The [Guide](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/guide.md) builds a feature step by step from this example. Before copying a ViewModel,
read [Subscription lifetimes](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/state-management.md#subscription-lifetimes) and the save/load
limitation in the [UI layer step](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/guide.md#4-ui-layer).

## How to delete it

Add your own feature first. The app does not build with the demo only removed: Room needs at least
one entity, `SyncWorker` needs a `Syncable` repository, and the app needs a start destination.

1. **Room**: in `:core:room`, replace `JetpackEntity` and `JetpackDao` with your own types in
   `JetpackDatabase`, `DaoModule`, `LocalDataSource` and `LocalDataSourceImpl`. Delete both files and
   `JetpackDaoTest`. `SyncAction` is declared in `JetpackEntity.kt`; move it first if you sync.
   Increase `version` in `JetpackDatabase`, even if you have only run the starter on your own device.
   Room fails to open an existing database whose tables changed under the same version.
2. **Firestore**: in `:firebase:firestore`, replace `FirebaseJetpack` in `FirebaseDataSource` and
   `FirebaseDataSourceImpl`, then delete it. The timestamp helpers used by the pull are in the same
   file; move them first if you sync. Change `firestore.rules` to match your model, as described in
   [Firestore Security Rules](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/firebase.md#firestore-security-rules).
3. **Repository**: in `:data`, remove `bindHomeRepository` from `RepositoryModule` and point
   `bindSyncable` at your repository. Delete `model/home`, `repository/home` and its test.
4. **App shell**: in `:app`, replace `HOME` and `START` in `TopLevelDestination`, and `homeEntries`,
   the add button and the `HOME` checks in `JetpackApp`.
5. **Module**: delete `feature/home`, and remove it from `settings.gradle.kts`,
   `app/build.gradle.kts` and the Dokka list in the root `build.gradle.kts`.
6. **REST example, optional**: `JetpackRestApi` and `NetworkPost` in `:core:network` are also demo
   code. Nothing above depends on them.
7. **Demo check**: delete `scripts/demo_boundary.toml`. The check that keeps demo code out of tests
   and docs passes without it.

If you have already released an app with the demo's tables, read
[schema changes](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/data.md#room-persistence-and-schema-changes) before step 1. Finish with
`just verify`.
