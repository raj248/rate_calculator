# Rate Calculator

A native Android app for tracking **piece-rate wages**. Each day you enter how many pieces you finished of each kind of work; the app works out the day's pay and the month's totals. Data is stored on the phone and can sync automatically to a private GitHub gist.

The app bar shows the name **Work Tracker**; the launcher shows **Rate Calculator** (`app_name` in `strings.xml`).

It is a Kotlin + Jetpack Compose rewrite of an earlier React Native (Expo) app, with one big addition: work types you manage yourself, each with its own rate.

## Features

- **Work types with their own rates.** Add, rename, re-rate, reorder and archive types (for example ₹2, ₹2.75 and ₹3 per piece). A type that was never used can be deleted; used ones are archived so past months stay readable.
- **Daily entries.** One pieces field per active work type, a live day total, a holiday switch, an optional note. Changing an entry's date moves it, and saving over an existing date asks first.
- **Months at a glance.** A summary card for the newest month, months grouped under year headers, and per month: total, working days, holidays, average per working day, the change in that average from the previous month, and a bar against your best month.
- **Month detail.** Stats, a "by work type" breakdown, and a day-by-day table with a column for every work type used that month. Tap a day to edit it.
- **Automatic sync to a GitHub gist.** Uploads after every change and checks the gist when the app opens. See [Sync](#sync).
- **Appearance.** Light, dark or system theme; five accent colours plus wallpaper colours on Android 12+; four text sizes.
- **Backup.** Export all data to a JSON file, or import one. Your old Expo app's `rate-data.json` can be imported too.

## How pay is calculated

- A day's pay is the sum of `pieces × rate` over its items. A holiday is worth 0.
- A month's **working days** are the days entered minus holidays, and the **average** is the total divided by working days. Only days that were actually entered count.
- **Rate changes apply from now on.** Every saved entry stores the rate it was entered at, so editing a work type's rate never changes an old month. When you later correct the pieces on an old day, its saved rate is kept.
- All sums are held in **paise** (a `Long`) and rates have at most 2 decimals, so there is no floating-point drift.

## Data format

The whole app state is one JSON document (format version 2). The same text is stored on the phone and in the gist.

```json
{
  "version": 2,
  "workTypes": [
    {"id": 1, "name": "₹2.75 work", "rate": 2.75, "archived": false, "sortOrder": 0},
    {"id": 2, "name": "₹2 work", "rate": 2.0, "archived": false, "sortOrder": 1}
  ],
  "days": {
    "2026-10-01": {"holiday": false, "items": [{"type": 1, "pieces": 126, "rate": 2.75}, {"type": 2, "pieces": 36, "rate": 2.0}], "note": null},
    "2026-10-03": {"holiday": true, "items": [], "note": null}
  },
  "updatedAt": 1765366200000
}
```

- Day keys are ISO dates, kept sorted so diffs of the gist stay readable.
- `WorkItem.rate` is the rate on that day; `WorkType.rate` is the current rate for new entries.
- A holiday is an explicit flag, so it can be told apart from a day that hasn't been entered yet.
- `updatedAt` (epoch milliseconds) changes on every edit and drives sync.
- The file lives at `filesDir/data.json` and is written atomically (`AtomicFile`).

### Importing the old app's data

The old Expo app stored months as `"MM-YYYY"`, days as `"DD"`, and each day as `[pieces at rate 1, pieces at rate 2]`, with `[0, 0]` meaning a holiday. Importing maps column 1 to work type 1 and column 2 to work type 2. Because the old app's first rate changed over time, the import dialog lets you give the earlier rate, the current rate, and the month the change took effect.

## Sync

Open **Settings → Sync with GitHub gist** and enter:

- the **gist ID** (a pasted gist URL also works),
- the **file name** inside the gist (default `rate-data.json`; if the gist has exactly one file, that file is used),
- a **personal access token**. Use a *classic* token with the `gist` scope. It is stored encrypted with an Android Keystore key, is never shown again, and is excluded from Android backups.

How it behaves:

- **Automatic:** about 1.5 seconds after the last edit, and once when the app opens. Network failures retry after 30 seconds, 2 minutes and 10 minutes. The switch in Settings turns it off.
- **Manual:** **Sync now** in Settings.
- **Who wins:** the app remembers the `updatedAt` both sides agreed on at the last sync. If only one side changed, it uploads or downloads. If **both** changed, nothing is overwritten automatically: the months screen shows a banner, and Settings asks whether to upload the phone's data or download the gist's.
- **Old-format gist:** the first time the gist still holds the old format, you get the import dialog, and the gist is then converted to the new format. Keep a copy of the old file first.
- A sync that has started always finishes, even if you leave the screen. An upload that is interrupted is recognised next time and is not mistaken for a conflict.

## Project structure

Package `com.rate.calculator` (`app/src/main/java/com/rate/calculator/`):

| Path | What it does |
| --- | --- |
| `RateApp.kt` | Application class. Holds the singletons (repository, settings, sync) and starts auto-sync. No DI framework. |
| `MainActivity.kt` | Compose `NavHost` and routes: `months`, `month/{yyyy-MM}`, `day/{yyyy-MM-dd}`, `work-types`, `settings`. Applies theme and font size. |
| `data/Models.kt` | `AppData`, `WorkType`, `WorkItem`, `DayRecord` (`@Serializable`). |
| `data/DataRepository.kt` | The data as a `StateFlow`, with serialised writes to `data.json`. |
| `data/WageCalculator.kt`, `Money.kt` | Pure pay and month maths; paise helpers and formatting. |
| `data/DayEditor.kt` | Pure logic behind the add/edit-day form. |
| `data/LegacyImporter.kt`, `WorkTypeOrder.kt` | Old-format import; reordering work types. |
| `data/SyncManager.kt`, `SyncPlanner.kt`, `GistClient.kt` | Sync engine, the pure sync decision, and the GitHub gist API (OkHttp). |
| `data/SettingsStore.kt`, `SecretBox.kt` | Preferences, and Keystore encryption for the token. |
| `ui/months/`, `ui/month/`, `ui/day/`, `ui/worktypes/`, `ui/settings/` | The screens, each with its ViewModel. |
| `ui/theme/Theme.kt` | Colour schemes, accents and font scaling. |

The architecture is MVVM: Compose screens observe `StateFlow`s exposed by ViewModels. Anything with real logic (pay maths, the day form, sync decisions, the months list model) is a pure Kotlin function with no Android dependencies, so it is covered by plain JVM unit tests.

## Tech stack

- Kotlin 2.3, Jetpack Compose (BOM 2025.12), Material 3, Navigation Compose, Lifecycle ViewModel
- kotlinx.serialization for JSON, OkHttp for the gist API
- AGP 9.3 (Kotlin built in), Gradle 9.5, Java 17, core library desugaring for `java.time`
- `minSdk` 24, `targetSdk` 36

## Building

Requirements: a recent Android Studio or IntelliJ IDEA with the Android plugin, JDK 17, and the Android SDK. Open the project folder and let Gradle sync. If the IDE flags a version in `gradle/libs.versions.toml`, accept its suggested update.

```bash
./gradlew assembleDebug          # debug APK in app/build/outputs/apk/debug/
./gradlew testDebugUnitTest      # unit tests
```

### Tests

Unit tests are in `app/src/test/`:

- `LegacyImportTest` runs a real old-format file (`src/test/resources/rate-data.json`) through the importer and checks the totals against the old app, including the rate change.
- `DayEditorTest`, `SyncPlannerTest`, `MonthsUiTest` and `WorkTypeOrderTest` cover the form logic, sync decisions, the months list model and reordering.

### Release APK

1. **Build → Generate Signed App Bundle or APK**, choose **APK**.
2. Create a keystore and **save it outside the project folder** (never commit it). Use the **release** variant.
3. The signed APK is written to `app/release/app-release.apk`.

Keep the keystore and its passwords safe: a phone only accepts an update signed with the same key. Raise `versionCode` in `app/build.gradle.kts` before each new release. To install the APK on another phone, that phone has to allow installs from the app you sent it with.

## Limitations

- Sync is whole-file: when both the phone and the gist changed, you choose one side; there is no day-by-day merge.
- Auto-sync retries only for a short while after a network failure, and not when the connection returns by itself. The next edit or app start triggers it again.
- With the largest text size, the month table's number columns can get tight.
- Release builds are not code-shrunk (`optimization` is off in `app/build.gradle.kts`).

## Possible next steps

- Merge changes day by day instead of choosing a side.
- Background sync with WorkManager and retry when the network returns.
- A horizontal scroll for the month table when there are many work types.