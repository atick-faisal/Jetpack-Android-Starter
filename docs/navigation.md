# Navigation

This template uses [Jetpack Navigation 3](https://developer.android.com/guide/navigation/navigation-3),
not `navigation-compose`. There is no navigation graph resource, no route strings, and no back-stack
argument bundle — destinations are typed keys, and a small `core/navigation` module owns the state and the
one class allowed to change it.

## Concepts

| Type | What it does | Where |
|---|---|---|
| `NavKey` | Marker for a destination. `@Serializable`, so it survives process death. | one per destination, next to its feature's entries (e.g. `HomeNavKey`, `ItemNavKey`) |
| `NavigationState` | Holds one back stack per top-level destination, plus the order they were visited in. | `core/navigation/src/main/kotlin/dev/atick/core/navigation/NavigationState.kt` |
| `Navigator` | The only thing that mutates `NavigationState`. | `core/navigation/src/main/kotlin/dev/atick/core/navigation/Navigator.kt` |
| `NavDisplay` | Renders the flattened back stack. | `app/src/main/kotlin/dev/atick/compose/ui/JetpackApp.kt` |
| `entry<T>` / `entryProvider` | Maps a `NavKey` type to a composable. | per-feature `navigation/*Navigation.kt` files |
| `ListDetailSceneStrategy` | Adaptive list/detail layout for wide windows. | `JetpackApp.kt`, `feature/home/.../navigation/HomeNavigation.kt` |

## Defining a destination

A destination with no argument is a `data object`; one with an argument is a `data class`:

```kotlin
// feature/auth/src/main/kotlin/dev/atick/feature/auth/navigation/AuthNavigation.kt
@Serializable
data object SignInNavKey : NavKey

// feature/home/src/main/kotlin/dev/atick/feature/home/navigation/HomeNavigation.kt
@Serializable
data class ItemNavKey(val itemId: String?) : NavKey
```

## Registering entries

Each feature module exposes an `EntryProviderScope<NavKey>` extension that registers its destinations.
Metadata (like `ListDetailSceneStrategy.listPane()`) attaches per entry, not per graph:

```kotlin
// feature/home/src/main/kotlin/dev/atick/feature/home/navigation/HomeNavigation.kt
fun EntryProviderScope<NavKey>.homeEntries(
    navigator: Navigator,
    onShowSnackbar: suspend (String, SnackbarAction, Throwable?) -> Boolean,
) {
    entry<HomeNavKey>(
        metadata = ListDetailSceneStrategy.listPane(),
    ) {
        HomeScreen(
            onJetpackClick = navigator::navigateToItem,
            onShowSnackbar = onShowSnackbar,
        )
    }

    entry<ItemNavKey>(
        metadata = ListDetailSceneStrategy.detailPane(),
    ) { key ->
        ItemScreen(
            itemId = key.itemId,
            onBackClick = { navigator.goBack(from = key) },
            onShowSnackbar = onShowSnackbar,
        )
    }
}
```

The app module combines each feature's entries under one `entryProvider { }` per graph (see
[Wiring `NavDisplay`](#wiring-navdisplay)). Each feature also declares `fun Navigator.navigateToX()`
extensions next to its keys, so the app can wire callbacks through that feature's public API.
A feature should not depend on another feature to call its extension; cross-feature wiring belongs
in the app:

```kotlin
fun Navigator.navigateToItem(itemId: String?) = navigate(ItemNavKey(itemId))
```

## Multi-back-stack state

`rememberNavigationState` builds one back stack per top-level destination (`subStacks`) plus a separate
stack recording the order those destinations were visited (`topLevelStack`):

```kotlin
// core/navigation/src/main/kotlin/dev/atick/core/navigation/NavigationState.kt
@Composable
fun rememberNavigationState(
    startKey: NavKey,
    topLevelKeys: Set<NavKey>,
): NavigationState {
    val topLevelStack = rememberNavBackStack(startKey)

    val subStacks = topLevelKeys.associateWith { topLevelKey ->
        key(topLevelKey) { rememberNavBackStack(topLevelKey) }
    }

    return remember(startKey, topLevelKeys) {
        topLevelStack.retainAll(topLevelKeys)
        if (startKey !in topLevelStack) topLevelStack.add(0, startKey)

        NavigationState(
            startKey = startKey,
            topLevelStack = topLevelStack,
            subStacks = subStacks,
        )
    }
}
```

> [!TIP]
> `key(topLevelKey)` ties each sub stack's saved-state slot to its destination. Without it, the slot
> depends on the position in the `associateWith` loop. If the tab order changes, a tab can silently come
> back with another tab's history after process death. `NavigationStateTest` (see [Testing](#testing)) is
> the regression test for this.

The two lines before `NavigationState(...)` repair a restored history. A feature flag, for example, can
remove a tab or change the start tab after the state was saved. Without them, the app crashes when it
tries to show a tab that no longer has a sub stack.

The repair needs the saved key's class to still exist. Navigation 3 restores each key by its class name,
so a saved history that names a deleted or renamed key class fails before these lines run.

`NavigationState` derives the current tab and current screen from those two stacks, and never mutates
itself — only `Navigator` does:

```kotlin
class NavigationState(
    val startKey: NavKey,
    val topLevelStack: NavBackStack<NavKey>,
    val subStacks: Map<NavKey, NavBackStack<NavKey>>,
) {
    val currentTopLevelKey: NavKey by derivedStateOf { topLevelStack.last() }
    val topLevelKeys: Set<NavKey> get() = subStacks.keys
    val currentSubStack: NavBackStack<NavKey>
        get() = subStacks[currentTopLevelKey]
            ?: error("Sub stack for $currentTopLevelKey does not exist")
    val currentKey: NavKey by derivedStateOf { currentSubStack.last() }
}
```

`NavDisplay` needs one flat list, not a map of stacks — the `toEntries` extension joins them in visit
order, which is also what makes back-from-another-tab return to the start tab rather than exiting the app.
It also gives each destination its saved state and `ViewModelStore`:

```kotlin
@Composable
fun NavigationState.toEntries(
    entryProvider: (NavKey) -> NavEntry<NavKey>,
): List<NavEntry<NavKey>> {
    val entriesByTopLevelKey = subStacks.mapValues { (topLevelKey, subStack) ->
        key(topLevelKey) {
            rememberDecoratedNavEntries(
                backStack = subStack,
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator(),
                ),
                entryProvider = entryProvider,
            )
        }
    }
    return topLevelStack.flatMap { entriesByTopLevelKey[it].orEmpty() }
}
```

Every tab's stack is decorated separately, even while the tab is off screen. The decorators clear a
destination's state once it leaves the stack they were given, and returning to the start tab removes the
other tabs from the flat list. Decorating only the flat list would therefore reset those tabs each time.

A ViewModel and its `rememberSaveable` state live until the destination is popped from its own stack. A
tab's root is never popped, so its ViewModel lives until the whole graph is removed, for example on
sign-out.

## The `Navigator`

`navigate(key)` picks its behavior from what kind of destination `key` is:

| `key` is... | Effect |
|---|---|
| the current top-level destination | pops its stack back to the root — "tap the selected tab again to go home" |
| another top-level destination | switches to it, preserving where the user was |
| anything else | pushes onto the current top-level destination's stack |

```kotlin
// core/navigation/src/main/kotlin/dev/atick/core/navigation/Navigator.kt
fun navigate(key: NavKey) {
    when (key) {
        state.currentTopLevelKey -> clearSubStack()
        in state.topLevelKeys -> goToTopLevel(key)
        else -> goToKey(key)
    }
}

fun goBack() {
    when (state.currentKey) {
        state.startKey -> Unit
        state.currentTopLevelKey -> state.topLevelStack.removeLastOrNull()
        else -> state.currentSubStack.removeLastOrNull()
    }
}

fun goBack(from: NavKey) {
    if (state.currentKey == from) goBack()
}

fun canGoBack(): Boolean = state.currentKey != state.startKey
```

Calling `goBack()` from the start key does nothing — there is nowhere left to go, and only the system back
handler finishes the activity. Use `canGoBack()` to decide whether to *handle* back at all (see
[Wiring `NavDisplay`](#wiring-navdisplay)).

A screen that closes itself should call `navigator.goBack(from = key)` with its own key, not
`navigator::goBack`. It stays composed while it animates out, so a second tap on back, or a save that
finishes just after a tab switch, can arrive when another screen is already in front. Naming the screen
makes that late call a no-op instead of closing the wrong one. Plain `goBack()` is for the system back
handlers.

### Entry identity and duplicate destinations

Two identities matter in this template:

- `Navigator` uses key equality when removing a destination from the **current** sub-stack before
  pushing it. `ItemNavKey("a")` and `ItemNavKey("b")` are different keys; navigating to `"a"` again
  moves that key to the top of this sub-stack. It does not remove an equal key from another tab.
- Navigation 3's entry decorators use `NavEntry.contentKey`. In the pinned Navigation 3 **1.2.2**,
  its default is the string **`"$key:${key::class}"`**, not the key object. The saveable-state decorator passes this
  value to `SaveableStateProvider`; lifecycle **2.11.1** uses it to select the ViewModel store owner.

For these data-class keys, different item IDs produce different default content keys. Sharing a key
**type** is therefore not itself a collision. Equal keys in two flattened tab stacks do collide; even
unequal custom keys of one class can collide if their `toString()` values are the same. `toEntries` gives each tab
its own saved state and ViewModel stores, but `NavDisplay` still tracks what it renders by content
key, so rendering duplicates together can fail rather than produce two independent screens. Within one
stack, simultaneous rendering of duplicate saveable-state keys can fail too. The resolved
[Compose saveable-state 1.13.1 sources](https://dl.google.com/dl/android/maven2/androidx/compose/runtime/runtime-saveable-android/1.13.1/runtime-saveable-android-1.13.1-sources.jar)
contain the duplicate-key check.

Keep a nested destination owned by one top-level stack when following the existing design. If two
tabs need independent instances of a shared screen, give them distinct destination keys (separate
key types are one option) and verify their content keys differ. Do not resolve this by overriding
`toString()` casually: identity must stay stable across restoration. An owner argument or custom
content-key policy requires a separately reviewed navigation design and restoration tests.

The version-specific behavior above was checked in the published
[Navigation 3 runtime sources](https://dl.google.com/dl/android/maven2/androidx/navigation3/navigation3-runtime-android/1.2.2/navigation3-runtime-android-1.2.2-sources.jar)
and [lifecycle decorator sources](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-viewmodel-navigation3-android/2.11.1/lifecycle-viewmodel-navigation3-android-2.11.1-sources.jar).
Recheck this behavior when upgrading those dependencies.

## Wiring `NavDisplay`

`JetpackApp` picks between two independent graphs based on `appState.isUserLoggedIn`. Each graph builds
its own `NavigationState`. Changing between signed-in and signed-out UI removes the previous
graph's composition; back in the new graph does not traverse the removed graph's navigation history:

| Graph | Composable | `startKey` | `topLevelKeys` |
|---|---|---|---|
| Signed-out | `SignedOutNavigation` | `SignInNavKey` | `setOf(SignInNavKey)` |
| Signed-in | `SignedInNavigation` | `TopLevelDestination.START.key` | `TopLevelDestination.keys` |

These are navigation boundaries, not data authorization or a complete account-reset protocol.
A direct account change that leaves `isUserLoggedIn` true does not itself select another graph.
Repositories, cached preferences and pending sync work need their own account handling.

The signed-in setup uses the enum's keys; the signed-out setup supplies `SignInNavKey` instead:

```kotlin
val navigationState = rememberNavigationState(
    startKey = TopLevelDestination.START.key,
    topLevelKeys = TopLevelDestination.keys,
)
val navigator = remember(navigationState) { Navigator(navigationState) }
```

`NavDisplay` renders the entries from [`toEntries`](#multi-back-stack-state), which already carry their
saved state and `ViewModelStore`:

```kotlin
// app/src/main/kotlin/dev/atick/compose/ui/JetpackApp.kt
NavDisplay(
    entries = navigationState.toEntries(
        entryProvider {
            homeEntries(navigator, onShowSnackbar)
            profileEntries(onShowSnackbar)
        },
    ),
    sceneStrategies = listOf(rememberListDetailSceneStrategy<NavKey>()),
    onBack = navigator::goBack,
)
```

`NavDisplay` installs its own back handler, but only while the current scene has entries behind it. The
two-pane list-detail scene (see below) has the list and detail as one scene with nothing behind it, so the
app also wires an explicit handler next to every `NavDisplay`:

```kotlin
BackHandler(enabled = navigator.canGoBack()) { navigator.goBack() }
```

### Add a destination to the app

1. Add the approved feature module as an app dependency, or keep the destination in its existing
   feature module. Expose its keys and entry-registration function publicly; the Screen can remain
   `internal` because the registration function calls it within that module.
2. Import and call that registration function inside the appropriate `entryProvider` in
   `JetpackApp.kt`: signed-out for authentication, signed-in for authenticated screens. Every key
   that can be pushed in that graph needs a matching entry. Do not register one key type twice.
3. For a tab, add an entry to `app/.../navigation/TopLevelDestination.kt` with its root key, selected
   and unselected icons, and app string resources for label/title. `keys` derives from enum entries;
   bar/rail items iterate those entries. Keep `START` pointing at the intended exit destination.
4. Wire list clicks to the feature's navigator extension with an ID, and a create action with null
   if following Item's create/edit convention. Home's create FAB is explicitly conditional on the
   current top-level key in `JetpackApp.kt`; another tab's create action needs its own condition and
   callback. Registering a tab does not supply that action automatically.
5. Preserve `toEntries`, the scene strategy and explicit `BackHandler`. Verify switching
   tabs preserves each sub-stack, selecting the current tab pops to its root, and back from another
   tab's root follows top-level history. Returning to the start tab clears that history; back at
   the start key is left to the system.

A screen pushed only inside a tab does not need a `TopLevelDestination` enum entry. Follow
[the feature guide](guide.md) for model, DI, resources, and testing steps.

## Adaptive list-detail

The signed-in `NavDisplay` installs `rememberListDetailSceneStrategy<NavKey>()`. An entry opts into it with
pane metadata — `HomeNavKey` is the list pane, `ItemNavKey` is the detail pane (both registered in
`homeEntries`, shown under [Registering entries](#registering-entries)). On a wide window the two render
side by side; on a phone they behave as separate screens, and which layout applies is decided entirely by
the scene strategy, not by the entries themselves.

One consequence: on a wide window the list pane is still on screen beside the detail, but the last key in
the back stack is the detail key. `JetpackApp.kt` tracks this explicitly rather than guessing from window
size, since guessing wrong stacks two top app bars on what should be a single full-screen destination:

```kotlin
val isAtTopLevel = navigationState.currentKey == navigationState.currentTopLevelKey
```

## Passing arguments to ViewModels

This template carries destination arguments on the `NavKey` itself and explicitly supplies them
to the factory; it does not decode those arguments from a `SavedStateHandle`. The
argument reaches the ViewModel through Hilt's assisted-injection support, using `ItemNavKey.itemId` as the
example end to end:

1. The key carries the argument:
   ```kotlin
   data class ItemNavKey(val itemId: String?) : NavKey
   ```
2. The entry reads it off the key and passes it to the composable:
   ```kotlin
   entry<ItemNavKey>(metadata = ListDetailSceneStrategy.detailPane()) { key ->
       ItemScreen(
           itemId = key.itemId,
           onBackClick = { navigator.goBack(from = key) },
           onShowSnackbar = onShowSnackbar,
       )
   }
   ```
3. The composable requests the ViewModel with a `creationCallback`:
   ```kotlin
   // feature/home/src/main/kotlin/dev/atick/feature/home/ui/item/ItemScreen.kt
   itemViewModel: ItemViewModel = hiltViewModel<ItemViewModel, ItemViewModel.Factory>(
       creationCallback = { factory -> factory.create(itemId) },
   ),
   ```
4. The ViewModel takes the argument through an `@AssistedInject` constructor:
   ```kotlin
   // feature/home/src/main/kotlin/dev/atick/feature/home/ui/item/ItemViewModel.kt
   @HiltViewModel(assistedFactory = ItemViewModel.Factory::class)
   class ItemViewModel @AssistedInject constructor(
       private val homeRepository: HomeRepository,
       @Assisted private val existingJetpackId: String?,
   ) : ViewModel() {

       @AssistedFactory
       interface Factory {
           fun create(existingJetpackId: String?): ItemViewModel
       }
       // ...
   }
   ```

Use `kotlinx.serialization.Serializable` on the real key declaration (as shown under
[Defining a destination](#defining-a-destination)); the abbreviated declaration in step 1 omits it.
The Screen uses `androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel`; factory annotations come
from `dagger.assisted`, and `HiltViewModel` from `dagger.hilt.android.lifecycle`.

Every destination that needs a keyed argument in its ViewModel follows this four-step chain.
The entry's ViewModel store retains an existing ViewModel; the creation callback supplies arguments
when that instance is first created. It is not a mechanism for updating an existing ViewModel's
arguments. Put identity-bearing arguments on the key and test restoration with two different IDs.

## Differences from Now in Android

`core/navigation` follows [Now in Android](https://github.com/android/nowinandroid) (NIA): the same
`NavigationState`, `Navigator` and `toEntries`. It differs on purpose in these places:

| This template | NIA | Why |
|---|---|---|
| Screens that close themselves call `goBack(from = key)` | Screens call `goBack()` | `ItemScreen` closes itself when a save finishes, which can be after the user has switched tabs. |
| `goBack()` does nothing at the start destination | It throws | A late or repeated call should not crash the app. |
| `canGoBack()` and an explicit `BackHandler` | Only `NavDisplay`'s own handling | Home is both the start tab and the list pane. In a two-pane window, back would exit the app instead of closing the item. |
| `key(topLevelKey)` around each tab's stack | No `key()` | Each tab restores its own history even if the tab order changes. |
| A restored tab history is repaired | It is used as saved | A saved tab that is no longer top level would crash the app. |
| Separate signed-in and signed-out graphs | One graph | NIA has no sign-in. |

NIA also supports deep links through a `deepLinkKey` parameter. This template does not.

This compares against NIA as of
[`9398ea77d`](https://github.com/android/nowinandroid/commit/9398ea77d) (October 2026). Check it again
when you bring over newer navigation changes from NIA.

## Testing

`core/navigation`'s own test suite covers this module directly — `NavigatorTest` builds a
`NavigationState` by hand and exercises `navigate()`/`goBack()`'s branches, while `NavigationStateTest`
drives an actual save/restore cycle with `StateRestorationTester` to guard the `key()` behavior described
under [Multi-back-stack state](#multi-back-stack-state). `NavigationEntriesTest` renders a real
`NavDisplay` to check when ViewModels and saved UI state are kept or cleared. See
`core/navigation/src/test/kotlin/dev/atick/core/navigation/` for all three. Run:

```bash
./gradlew :core:navigation:testDebugUnitTest :feature:home:testDebugUnitTest
```

When adding a destination, test equal-key re-navigation, distinct argument keys, top-level history,
and restoration. If extending cross-tab identity, include a real decorated `NavDisplay` test;
`NavigatorTest` alone does not exercise saveable-state or ViewModel-store collisions. On a device,
check system and toolbar back in narrow/wide layouts and sign-in/sign-out graph changes.

## Further reading

- [Architecture](architecture.md) — where `core/navigation` sits in the module graph
- [State Management](state-management.md) — how `StatefulComposable` and `OneTimeEvent` interact with
  navigation events like `ItemViewModel`'s `navigateBack`
- [Guide](guide.md) — adding a new feature, including its destinations
