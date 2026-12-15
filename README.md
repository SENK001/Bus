# Bus Schedule（班车查询）

An Android app for viewing and managing bus/shuttle routes and their departure times.
The UI is localized in Chinese (Simplified).

- Package: `com.senk.bus`
- Single-module Gradle project (`:app`)
- Current app version: `1.1.0` (versionCode `100100`)

## Features

- **Route management** — create, edit and delete routes (name, origin, destination).
  The "add" action lives in the toolbar menu; there is no FAB.
- **Schedule management** — add departure times for a route with a custom hour/minute wheel picker
  (`WheelPicker`); edit or delete an existing departure from the schedule list's edit dialog.
- **AI screenshot import** — pick a timetable screenshot from the system photo picker, preview it,
  add optional context, and send it to an OpenAI-compatible multimodal Chat Completions endpoint.
  The returned JSON is validated, normalized and deduplicated, then shown for confirmation before
  routes and departure times are imported. AI import merges into existing data and leaves current
  default/favorite flags untouched.
- **Model settings** — configure the API base URL, model name and API key in the app. The base URL
  must use HTTPS; the key is encrypted with an Android Keystore AES-GCM key and is never logged.
- **Next departure** — every route card shows its next departure time; the schedule list highlights
  the next departure with a `NEXT` badge and a summary card with the time and countdown. Both screens
  re-render at the top of every minute so the displayed "next" departure stays correct.
- **Favorites & default route** — mark routes as favorite and choose one default route. The route
  list is ordered default → favorite → newest.
- **Home-screen widget** — a `RemoteViews` collection widget lists all routes with their next
  departure time. Tapping a row opens that route's schedule list; the widget refreshes on data
  changes, when the app comes to the foreground, and through an alarm scheduled around the next
  departure time.
- **Import / export** — copy all data to the clipboard as Base64-encoded JSON (`version: 2`) and
  import it back. Import validates fields and `HH:mm` times, skips invalid entries, merges duplicate
  routes, keeps at most one default route and reports imported/skipped counts.
- **Redesigned UI** — custom light/dark color roles (transit blue + teal accents), rounded cards,
  icon tiles, clear empty states, highlighted next-departure cards and a full-size time preview on
  the wheel picker screens.
- **Dark mode** — the app uses the Material3 DayNight theme with a custom DayNight color scheme;
  the widget ships its own light/night color sets. No screen relies on hardcoded light-only colors.
- **Edge-to-edge UI** — transparent system bars with manual window-inset padding.
- **Accessibility** — toolbar navigation exposes a content description; text colors follow the
  current theme.

No runtime permissions are requested. The app declares the normal `INTERNET` permission for the
optional AI import; all other features work offline. The only declared components are `MainActivity`,
the widget provider and the widget's `RemoteViewsService`.

## Tech Stack

| Category         | Value                                                                                                             |
|------------------|-------------------------------------------------------------------------------------------------------------------|
| Language         | Kotlin (all production/test code, including Room entities); JVM target 11                                         |
| Kotlin toolchain | AGP 9 built-in Kotlin 2.2.10 — no `kotlin-android` plugin; Room via KSP                                           |
| UI toolkit       | Material3 1.13.0, AppCompat 1.7.1, RecyclerView 1.4.0, Fragment 1.8.9, LiveData 2.10.0                            |
| Persistence      | Room 2.8.4 processed with KSP 2.2.10-2.0.2                                                                        |
| Serialization    | kotlinx-serialization-core 1.8.1 (explicit alignment: Room migration tooling needs 1.8.1, lifecycle brings 1.7.3) |
| Time picker      | `WheelPicker` (JitPack: `com.github.open-android:WheelPicker:v1.0.0`)                                             |
| Build            | Gradle 9.4.1 (wrapper), Android Gradle Plugin 9.0.0, JDK 17 for Gradle                                            |
| SDK levels       | minSdk 29 (Android 10) · targetSdk 36 · compileSdk 36                                                             |
| Tests            | JUnit 4.13.2 (JVM) + AndroidX Test/Espresso + Room testing (instrumented)                                         |
| CI               | GitHub Actions — build/test/lint on `main` and PRs, signed release on `v*` tags                                   |

## Getting Started

### Prerequisites

- JDK 17 for Gradle (Kotlin/Java bytecode target is 11).
- Android SDK with **Platform 36** and **Build-Tools 36.0.0** installed.
- A device or emulator running API 29+.

The custom `WheelPicker` dependency is resolved from JitPack, so the first build needs network
access to `https://jitpack.io`.

### Build

```bash
./gradlew assembleDebug           # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease         # app/build/outputs/apk/release/
./gradlew test                    # JVM unit tests
./gradlew lintDebug               # Android lint
./gradlew connectedAndroidTest    # instrumented tests (needs a device/emulator)
```

Release builds are **unsigned by default**: the repository contains no keystore. To sign locally,
provide all four environment variables; when `RELEASE_KEYSTORE_FILE` is unset the release build type
stays unsigned:

```bash
RELEASE_KEYSTORE_FILE=/absolute/path/to/release.jks \
RELEASE_STORE_PASSWORD='...' \
RELEASE_KEY_ALIAS='...' \
RELEASE_KEY_PASSWORD='...' \
./gradlew assembleRelease
```

### Version strategy

`versionCode = 100100` / `versionName = "1.1.0"` are intentionally static. A release is an explicit
step: bump both values in `app/build.gradle`, commit, then push a `v*` tag. The tag name drives the
published artifact name (`Bus_<tag>.apk`).

## Architecture

Single-Activity app with manually managed child fragments. `AddEditRouteViewModel` retains the route
form fields; most other screens use fragment-local state. There is no DI framework and no Navigation
Component.

All production, unit-test and instrumented-test code is Kotlin (`.kt`) — there are no `.java` sources.
Kotlin sources use the standard `src/main/java`, `src/test/java` and `src/androidTest/java`
directories.

```
MainActivity (edge-to-edge, launchMode=singleTop)
  └── QueryFragment (navigation host: child FragmentManager + manual back stack)
        ├── RouteListFragment        route list, next departures, import/export, long-press menu
        ├── ScheduleListFragment     schedule list, next-departure card, edit dialog, minute ticker
        ├── AddEditRouteFragment     add/edit route form
        ├── AddEditScheduleFragment  add a departure time with the wheel picker
        ├── AiImportFragment         screenshot picker, AI parse, preview and confirmed import
        └── SettingsFragment         OpenAI-compatible endpoint, model and API key

Home screen
  └── BusWidgetProvider (AppWidgetProvider) + BusWidgetService (RemoteViewsService)
        ├── res/layout/widget_bus.xml
        └── res/layout/widget_bus_item.xml
```

### Package layout

```
com.senk.bus
├── MainActivity.kt                  single Activity, edge-to-edge, widget-intent handling
├── ai/
│   ├── AiSettings.kt                endpoint/model/key validation + endpoint resolution
│   ├── AiSettingsStore.kt           private SharedPreferences + encrypted API key
│   ├── ApiKeyCipher.kt              Android Keystore AES-GCM encryption
│   ├── AiClient.kt                  HTTPS Chat Completions request + HTTP/Bearer handling
│   ├── AiScreenshotProtocol.kt      request payload, assistant-content parsing, route/time merge
│   ├── ScreenshotEncoder.kt         picker URI → original or downsampled JPEG data URL
│   ├── ScreenshotTiling.kt          pure 1600px tile plan / overlap / decode-sample helper
│   └── AiException.kt               typed failures mapped to localized UI messages
├── data/
│   ├── AppDatabase.kt               Room singleton ("bus_database", schema v2)
│   ├── AppExecutors.kt              disk IO ("bus-disk-io") + network IO ("bus-network-io")
│   ├── NextDeparture.kt             pure-Kotlin HH:mm / next-departure helpers (unit tested)
│   ├── RouteImporter.kt             shared transactional route/schedule merge (clipboard + AI)
│   ├── dao/
│   │   ├── RouteDao.kt              route CRUD, favorites, default, sync list
│   │   └── ScheduleDao.kt           schedule CRUD, per-route and all-schedules sync queries
│   └── entity/
│       ├── Route.kt                   Kotlin @Entity: id, name, origin, destination, flags
│       └── Schedule.kt                Kotlin @Entity: id, routeId (FK → CASCADE, indexed), time
├── ui/
│   ├── QueryFragment.kt             child-fragment navigation host (500 ms navigation debounce)
│   ├── RouteListFragment.kt         route list + minute ticker + import/export
│   ├── ScheduleListFragment.kt      schedule list + banner + minute ticker + edit dialog
│   ├── AddEditRouteFragment.kt      route add/edit form
│   ├── AddEditRouteViewModel.kt     retains route form state across config changes
│   ├── AddEditScheduleFragment.kt   schedule add screen (edit uses the list dialog)
│   ├── AiImportFragment.kt          screenshot picker, AI request, result preview, confirmed import
│   ├── SettingsFragment.kt          model API/model/key form with validation
│   ├── WheelTimePicker.kt           wraps two WheelPicker views into an hour:minute picker
│   └── adapter/
│       ├── RouteAdapter.kt          route cards (DiffUtil)
│       └── ScheduleAdapter.kt       schedule rows + "NEXT" badge (DiffUtil)
└── widget/
    ├── BusWidgetProvider.kt         AppWidgetProvider: RemoteViews, click templates, alarm refresh
    └── BusWidgetService.kt          RemoteViewsService: list rows and next-departure times
```

### Data model

```
routes
├── id             INTEGER  (primary key, auto-generated)
├── name           TEXT     (not null)
├── origin         TEXT     (not null)
├── destination    TEXT     (not null)
├── isFavorite     INTEGER  (boolean)
└── isDefault      INTEGER  (boolean)

schedules
├── id             INTEGER  (primary key, auto-generated)
├── routeId        INTEGER  (FK → routes.id, ON DELETE CASCADE, indexed)
└── departureTime  TEXT     (strict HH:mm, default "00:00")
```

Room schema version is **2** and `exportSchema = true`; schema history is exported under
`app/schemas/` and future schema changes must bump the version and add a `Migration` to
`AppDatabase`. `android:allowBackup` is enabled, so the database is included
in Android auto-backup by default.

### Next-departure calculation

All "next departure" math lives in `com.senk.bus.data.NextDeparture` (pure Kotlin, no Android
dependencies, covered by JVM tests in
`app/src/test/java/com/senk/bus/data/NextDepartureTest.kt` — 13 cases):

- `nowHHmm()`, `isValid(String)`, `parseMinutes(String)`, `format(int)`, `minutesUntil(from, to)` —
  all midnight-wrap aware; invalid times return `-1` instead of throwing;
- `find(nowHHmm, schedules)` — returns `time`, `remainingMinutes` and the matching `Schedule`, or
  `null` when no valid entry exists. It is order-independent and skips invalid entries; when every
  valid time has already passed it returns tomorrow's earliest departure.

DAOs return schedules in `departureTime ASC` order for display, but callers must not rely on ordering
for correctness — use `NextDeparture.find(...)` instead of raw string comparison.

### Threading model

`AppExecutors.diskIO(...)` is a single-thread executor (named `bus-disk-io`) used for every Room
read/write that does not return `LiveData`. Room `LiveData` queries observe on the main thread.
`AppExecutors.networkIO(...)` is a separate single-thread executor (`bus-network-io`) for AI requests,
so a slow or timed-out model call never blocks database writes, import/export or widget refresh work.

Background work must never call `requireContext()`, `requireActivity()`, `getString()` or touch
views. Capture `final Context appContext = requireContext().getApplicationContext()` and any strings
or data on the main thread first; return to the UI with `runOnUiThread`/`view.post` and guard with
`isAdded()`/`getView() != null` before touching views.

### UI behavior details

- `RouteListFragment` recomputes per-route next departures at the top of each minute (and immediately
  after the list changes).
- `ScheduleListFragment` re-sorts schedules by proximity to "now" every minute, keeps the `NEXT`
  badge attached to the actual next schedule id, and shows the next time/countdown card.
- `QueryFragment` applies a 500 ms debounce to navigation entries and pops the child back stack synchronously
  (`popBackStackImmediate`), so fast double taps/back presses cannot skip a level.
- Save/delete actions show feedback only after the database write succeeds; failures keep the page
  and inputs intact.
- Route cards show default/favorite badges, origin → destination and either the next departure or a
  "no schedules" hint; both empty states have a direct add button. The add route and add schedule
  forms have a header and outlined input/field cards; the wheel screens show a large live preview.

## Home-Screen Widget

`BusWidgetProvider` (declared in `AndroidManifest.xml`) renders a scrollable list with
`BusWidgetService` (`RemoteViewsService`).

- Rows show route name, origin → destination and the next departure time. All routes are listed in
  the same order as the app: default routes first, then favorites, then by ID descending.
- Row clicks use an explicit `PendingIntent` to `MainActivity` with the collection template created
  as `FLAG_MUTABLE` (required for fill-in intents) plus `FLAG_ACTIVITY_SINGLE_TOP |
  CLEAR_TOP`; `MainActivity` is `launchMode="singleTop"`, handles `onNewIntent`, looks the route up
  in the database (showing a toast when it no longer exists) and then opens the schedule list.
- Data is refreshed via `BusWidgetProvider.notifyDataChanged(...)` after data mutations and when the
  app resumes. In addition, an `AlarmManager` alarm (`setAndAllowWhileIdle` — inexact, no
  exact-alarm permission) fires a `WIDGET_REFRESH` broadcast one second after the earliest next
  departure and reschedules itself. If no departure exists, or the query fails, a 30-minute fallback
  refresh is used. `updatePeriodMillis` is 30 minutes as an extra safety net.
- Widget colors live in `res/values/widget_colors.xml` + `res/values-night/widget_colors.xml`;
  widget-only strings live in `res/values/strings_widget.xml` (labels shared with the app stay in
  `strings.xml`). Every widget `TextView` sets an explicit color so RemoteViews do not depend on a
  theme context.
- `bus_widget_info.xml` provides `previewLayout` and `targetCellWidth/Height` (4×2). The collection
  APIs (`setRemoteAdapter(Intent)`, `notifyAppWidgetViewDataChanged`) are deprecated since API 31/37
  but still work; migrating to `RemoteCollectionItems` is a known follow-up.

## Import / Export

All data is copied to the system clipboard as Base64-encoded JSON. Export uses `Base64.NO_WRAP`;
import tolerates `Base64.DEFAULT` (line-wrapped input). The JSON root contains a version field:

```json
{
  "version": 2,
  "routes": [
    {
      "name": "Shuttle A",
      "origin": "Office",
      "destination": "Station",
      "isFavorite": true,
      "isDefault": false,
      "schedules": [
        { "departureTime": "08:30" },
        { "departureTime": "17:00" }
      ]
    }
  ]
}
```

Import behavior (shared by clipboard import and AI screenshot import through `RouteImporter`):

- clipboard content is read defensively (missing/non-text clip → import error);
- routes with an empty name/origin/destination are skipped and counted;
- departure times must match strict `HH:mm` (`NextDeparture.isValid`); invalid times are skipped and
  counted (they are never persisted);
- the whole import runs inside one `db.runInTransaction(...)`; live data is refreshed once afterward
  and the widget is notified;
- duplicate routes (same name + origin + destination) are merged: the existing route is reused and
  only departure times that do not already exist are inserted; re-importing the same payload is
  idempotent;
- at most one route keeps `isDefault = true` (for clipboard import, existing defaults are cleared
  first and the first imported default wins); `isFavorite` is only ever set to true while merging;
- the result toast reports imported routes / skipped entries (`import_result`).

`version` is currently written for forward compatibility only — the importer accepts any payload that
contains a valid `routes` array and ignores the field. Bump the version when the format changes.

## AI Screenshot Import

- **Entry points** — the route-list hero card and overflow menu open `AiImportFragment`; settings
  are available from the overflow menu and from the "not configured" notice on the AI screen.
- **Settings** — `AiSettings` defaults to DeepSeek's OpenAI-compatible endpoint
  (`https://api.deepseek.com`) and model `deepseek-flash`. The base URL
  must be an HTTPS URL with a host and no query/fragment; either a base (`…/v1`) or a complete
  `/chat/completions` URL is accepted. The API key is required, trimmed and encrypted by
  `ApiKeyCipher` using an Android Keystore AES-256-GCM key. `AiSettingsStore` stores the ciphertext
  with the endpoint/model in app-private SharedPreferences. The key is never logged. Only the Room
  database is included in auto backup, so the AI preferences stay device-local.
- **Request** — `AiClient` sends `POST <endpoint>` on the network executor with
  `Authorization: Bearer <key>`, `Content-Type: application/json; charset=utf-8` and `Accept:
  application/json`. The JSON body has `model` plus Chat Completions `messages`: a system prompt that
  locks the output schema, treats screenshot text as data rather than instructions, and forbids
  using world knowledge to fill missing train numbers or station names. The prompt requires verbatim
  transcription, complete name/origin/destination plus at least one visible departure time per
  route, and omission when the screenshot is unclear or cut off. The user message contains a strict
  text prompt, optional context that is explicitly limited to disambiguation (never a source of new
  facts), and a `data:<mime>;base64,…` `image_url`. `response_format` and `temperature` are
  intentionally omitted for wider provider compatibility. Connect timeout is 15 s and read timeout
  is 90 s. Each `image_url` explicitly requests `detail: "high"`. Images wider than 1600 px are
  scaled to that width; images taller than 1600 px are split into overlapping 1600 px-tall tiles
  (120 px overlap). All tiles are sent as separate `image_url` blocks in the same user message, and
  the prompt tells the model to treat them as one long screenshot, merge duplicate rows/times, and
  never invent missing fields. Real-device testing showed the old whole-image 2048 px cap halved a
  991×2101 timetable screenshot to about 496×1050 and caused wrong station names and departure
  times; tiling avoids that loss for tall screenshots.
  Redirects are not followed, so the Bearer token is never forwarded to an unexpected URL.
- **Screenshot handling** — `ActivityResultContracts.GetContent()` opens the system picker (no
  storage permission). PNG/JPEG/WebP images within one 1600 px tile and 4 MiB are sent unchanged.
  Otherwise [ScreenshotEncoder] uses `BitmapRegionDecoder` to read each planned band only, scales it
  to the tile size, and encodes PNG tiles losslessly (or JPEG at quality 92 for other sources).
  This keeps memory bounded for very tall screenshots. The picker itself grants access only to the
  selected image. The AI screen previews it before parsing, allows an optional note, and keeps the
  flow cancellable by navigating back.
- **Response contract** — the assistant message content is extracted from `choices[0].message`
  (string or text-part array), Markdown fences are stripped, and `routes[]` is parsed. Supported
  aliases include `route/routeName`, `from/start`, `to/end`, `times/schedules` and Chinese field
  names. Each route requires non-empty name, origin and destination; missing routes and invalid
  times are counted as skipped. Times are normalized to `HH:mm` (single-digit hour and full-width
  colon accepted), deduplicated, sorted and merged for routes with the same name + origin +
  destination. Only routes with a complete identity survive.
- **Preview and import** — results are rendered as cards (name, origin → destination, times) and are
  not written until the user taps "导入 N 条路线". Import reuses `RouteImporter` and reports the
  imported/skipped counts. AI results have `isFavorite = false` and `isDefault = false` and pass
  `replaceDefaults = false`, so an existing default route/favorite is preserved; importing the same
  payload again is idempotent because existing times are not duplicated.
- **Errors** — settings/network/timeout/HTTP/invalid-response/image errors are typed in `AiException`
  and mapped to Chinese strings in the fragment. HTTP error details are taken from the provider's
  `error.message` (or a shortened plain-text body) and never include the API key. A response with no
  routes shows a no-routes error instead of an empty import.
- **Permissions/privacy** — requires only the normal `INTERNET` permission for this feature; no
  runtime permissions are added. The screenshot is sent only to the endpoint the user configures;
  users should choose a provider they trust. Network calls run on `bus-network-io`.

## Dark Mode & Resource Conventions

- `Theme.Bus` inherits `Theme.Material3.DayNight.NoActionBar` and overrides the Material color roles
  with the custom transit-blue + teal palette. Night values are in `values-night/colors.xml`;
  the theme references color resources so DayNight swaps automatically, so no
  `values-night/themes.xml` is needed.
- Layouts use theme attributes (`?attr/colorOnSurface`, `?attr/colorSurface`,
  `?attr/colorOnSurfaceVariant`, `?attr/colorPrimary`, `?attr/colorError`) instead of hardcoded
  colors. The `NEXT` badge is the one exception: it keeps white text on its fixed green background
  for contrast.
- Concrete colors only needed outside a theme context (e.g. the dialog background) live in
  `values/colors.xml` with a matching night value in `values-night/colors.xml`.
- The launcher icon is a single adaptive icon in `res/mipmap-anydpi-v26/` with a `<monochrome>`
  layer. The `-v26` qualifier is required for `<adaptive-icon>` XML — moving it to `mipmap-anydpi`
  makes AAPT fail to link `@mipmap/ic_launcher`.
- User-visible strings live in `values/strings.xml`, accessibility-only strings in
  `values/strings_accessibility.xml`, widget-only strings in `values/strings_widget.xml`.

## CI/CD

`.github/workflows/android.yml` (least-privilege `contents: read`, release job elevates to
`contents: write`; concurrency cancels superseded runs):

| Trigger                                       | What runs                                                                                                                                                                                                                                               |
|-----------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Push to `main`, pull request targeting `main` | JDK 17 + Android SDK, `sdkmanager "platforms;android-36" "build-tools;36.0.0"`, `./gradlew --no-daemon assembleDebug test lintDebug`, upload `debug-apk` artifact (7 days)                                                                              |
| Push of a `v*` tag                            | Runs the build job first, then decodes `RELEASE_KEYSTORE_BASE64` to a temp keystore, runs `./gradlew --no-daemon assembleRelease` with the signing env vars, copies the APK to `dist/Bus_<tag>.apk`, publishes it with `softprops/action-gh-release@v2` |

Repository secrets required by the release job:

| Secret               | Purpose                                  |
|----------------------|------------------------------------------|
| `SIGNING_KEY`        | Base64-encoded release keystore (`.jks`) |
| `KEY_STORE_PASSWORD` | Keystore password                        |
| `ALIAS`              | Key alias inside the keystore            |
| `KEY_PASSWORD`       | Key password                             |

Creating the keystore secret:

```bash
base64 -w 0 release.jks        # Linux/macOS
# PowerShell:
[Convert]::ToBase64String([IO.File]::ReadAllBytes("release.jks"))
```

## Known Limitations / Follow-ups

The current code intentionally keeps a small, dependency-light architecture; the following are known
and accepted for now:

- **State layer is still partial**: route add/edit form state is retained by `AddEditRouteViewModel`,
  but most screens (including the AI screen) still use Fragment-local state and manual navigation
  (no Navigation Component).
- **Room evolution is now baseline-ready**: schema export is enabled, migration test coverage exists
  for 1→2, and schedules enforce per-route unique departure times; additional constraints still need
  planned migrations.
- **Widget APIs**: collection `RemoteViews` APIs are deprecated; per-widget configuration (each
  instance showing a fixed route) is not implemented, and the alarm is inexact and can be delayed
  in Doze.
- **Testing**: JVM tests cover `NextDeparture`, `RouteTransfer`, `AiSettings` and the AI screenshot
  protocol (`AiScreenshotProtocolTest`: payload, assistant content, code fences, aliases, time
  normalization, dedupe/merge, invalid-entry counting and segmented image payloads), plus
  `ScreenshotTilingTest` for overlap, scaling, coverage and decode-sample calculations. Room
  instrumented tests cover DAO, migration and shared importer behavior (including default
  preservation and idempotent merge). UI-flow coverage is still limited, and CI does not call a paid
  model.
- **AI limitations**: only OpenAI-compatible Chat Completions endpoints are supported (not Azure's
  `api-key`/`api-version` scheme or Anthropic's native API); HTTP endpoints are rejected; accuracy
  depends on the selected vision model and screenshot quality; very wide images are scaled to
  1600 px and tall screenshots are tiled with overlap; there is no streaming, retry UI or local OCR
  fallback. AI import never sets favorites/defaults.
- **Kotlin + KSP toolchain**: Room is processed with KSP. KSP currently registers its generated
  sources through the Kotlin source-set DSL, so `gradle.properties` sets the experimental
  `android.disallowKotlinSourceSets=false`; remove it once KSP supports AGP 9 built-in Kotlin without
  that flag.
- **Lint**: build is clean (0 errors); the remaining warnings are for newer library/SDK versions.
  The accepted `ObsoleteSdkInt` false positive for the required `mipmap-anydpi-v26` folder is
  suppressed in `app/lint.xml`.
- **Packaging**: `versionCode`/`versionName` are static (bumped manually at release time); the app is
  Chinese-only (no translated resource folders); `WheelPicker` comes from JitPack.
- **No screenshots** are stored in the repository yet.

## Documentation

| File                | Contents                                         |
|---------------------|--------------------------------------------------|
| `README.md`         | This file — project overview (English)           |
| `docs/README_CN.md` | Chinese translation of this README               |
| `AGENTS.md`         | AI/agent guidance for working in this repository |
| `LICENSE`           | MIT license                                      |

Local-only artifacts are excluded from version control: historical audit/fix reports are kept in
`.reports/` (git-ignored), and IDE/tooling folders (`.idea/`, `.gradle/`, `.kotlin/`, `.claude/`) are
ignored as well.

## License

[MIT](LICENSE)

---

[中文版](docs/README_CN.md)
