# Module :core:network

**Purpose:** Retrofit/OkHttp REST client plus connectivity monitoring. An independent option for a
plain backend — `HomeRepositoryImpl` doesn't use it; it syncs through Firestore only.

## Key APIs

| API | What it does |
|---|---|
| `JetpackRestApi` | `getPosts(): List<NetworkPost>`, `getPost(id): NetworkPost` — a demo REST endpoint (`jsonplaceholder`-style `/photos`), unrelated to the `Jetpack` domain model |
| `NetworkDataSource` / `NetworkDataSourceImpl` | Wraps `JetpackRestApi` on `@IoDispatcher`; throws on error, caught by callers via `suspendRunCatching` |
| `NetworkUtils` / `NetworkUtilsImpl` | `getCurrentState(): Flow<NetworkState>` — initial `CONNECTED`/`UNAVAILABLE`, then callback `CONNECTED`/`LOST`/`UNAVAILABLE` (blocked traffic is `UNAVAILABLE`, API 29+); `LOSING` is only logged |

```kotlin
// core/network/src/main/kotlin/dev/atick/core/network/api/JetpackRestApi.kt
interface JetpackRestApi {
    @GET("photos")
    suspend fun getPosts(): List<NetworkPost>

    @GET("photos/{id}")
    suspend fun getPost(@Path("id") id: Int): NetworkPost
}
```

## Gotchas

- Each collection registers a default-network callback, then samples the active network’s
  `NET_CAPABILITY_INTERNET` unless a callback has already reported. Consecutive duplicates are
  collapsed. Availability reports `CONNECTED`; capability changes are only logged. This does not check
  `NET_CAPABILITY_VALIDATED` or guarantee reachable Internet access. A network lost while Android is
  still completing the registration can be missed.
- Traffic that Android blocks for the app reports `UNAVAILABLE`, but only from API 29. `CONNECTED` can
  appear briefly first.
- Write endpoint paths without a leading slash. With one, Retrofit drops any path in the base URL.
- Debug builds log URLs, headers and full request and response bodies. Only these names are redacted:
  the `Authorization`, `Proxy-Authorization`, `Cookie`, `Set-Cookie` and `X-Api-Key` headers, and the
  `token`, `access_token`, `key` and `api_key` query parameters. Add the names your API uses in
  `InterceptorModule`. A token in a URL path or a body is still logged.
- Coil’s `DebugLogger` also logs image URLs in debug builds, without any redaction. If your image URLs
  carry credentials, remove it from `CoilModule`.
- `NetworkState.LOSING` is declared but never emitted; the callback logs it without
  sending a state.
- The app uses this module’s connectivity monitor and shared image-loader configuration even
  though Home uses Firestore. REST integration is an optional extension; see the data guide.
- The base URL is a build secret, not a constant: the Gradle Secrets plugin reads `BACKEND_URL` from
  `secrets.defaults.properties` (version-controlled default) or `local.properties` (real value,
  gitignored) into `BuildConfig.BACKEND_URL`, consumed by `RetrofitModule`. Other keys are ignored. To
  read a new one, add it to the `ignoreList` pattern in this module’s `build.gradle.kts`.

## Related Documentation

- [Data Layer](https://github.com/atick-faisal/Jetpack-Android-Starter/blob/main/docs/data.md) — the four data sources and where each is actually used
