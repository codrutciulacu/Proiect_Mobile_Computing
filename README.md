# Spoonful

Spoonful helps you plan meals, save recipes and build a shopping list that keeps working when you
have no internet, for example in a supermarket with no signal.

It is an Android app (Kotlin, Jetpack Compose) built for the Mobile Computing course. The app is
**offline-first**: every screen reads from a local Room database, and a background sync keeps it
in step with a Supabase backend.

## Features

- **Home:** today's planned meals and your go-to favorites.
- **Recipes:** browse, search by title or ingredient, filter by category, create, edit and delete recipes.
- **Meal planner:** plan breakfast, lunch and dinner for the week; replace or move a planned meal.
- **Favorites:** recipes you marked with the heart.
- **Shopping list:** built from the week's planned meals, with equal ingredients merged and
  check-offs that survive a restart.
- **Account:** email and password sign-in; your data follows the account to another phone.

## Setup

### Requirements

- Android Studio (a recent stable version) with JDK 17
- An emulator or phone with Android 7.0 (API 24) or newer
- Access to the team's Supabase project (ask a team member for the URL and publishable key)

### 1. Clone and open

```powershell
git clone https://github.com/codrutciulacu/Proiect_Mobile_Computing.git
```

Open the folder in Android Studio and let Gradle sync. The Gradle wrapper (Gradle 9.9) downloads
itself; there is nothing else to install.

### 2. Add the Supabase keys

Add two lines to `local.properties` in the project root. This file is git-ignored, so the keys
are never committed.

```properties
SUPABASE_URL=https://<project-ref>.supabase.co
SUPABASE_ANON_KEY=sb_publishable_...
```

Use the **publishable key** (Supabase dashboard: Project Settings → API Keys). Never put a secret
key (`sb_secret_...`) or the legacy `service_role` key in the app.

Without these lines the app still builds, but it cannot sign in or sync.

### 3. Run

Run the `app` configuration from Android Studio, or install the debug build from a terminal:

```powershell
.\gradlew installDebug
```

On the first launch, create an account or sign in with email and password. A new account gets a
confirmation email; confirm it, then sign in. The first sign-in needs internet. After that the
session is saved on the phone and the app works offline.

### 4. Run the tests

```powershell
.\gradlew testDebugUnitTest
```

```powershell
.\gradlew connectedDebugAndroidTest
```

The first command runs the unit tests on the computer. The second runs the instrumented tests
(Room, migrations, Supabase) on a running emulator. The Supabase tests need a test user; see
[docs/testing.md](docs/testing.md) and [docs/supabase-setup.md](docs/supabase-setup.md).

GitHub Actions builds the app and runs the unit tests on every push to `main` and every pull
request into it (`.github/workflows/android.yml`). It reads the Supabase keys from the repository secrets.

## Project structure

All app code is in `app/src/main/java/com/university/proiect/mobile/computing/`:

| Package | What is in it |
| --- | --- |
| `ui/screens/` | One folder per screen: the composable and its ViewModel |
| `ui/theme/` | Colors, typography and the Material 3 theme |
| `model/` | Domain models used by the UI (`Recipe`, `PlannedMeal`, `ShoppingListItem`, ...) |
| `di/` | Hilt modules that provide the database, DAOs and repositories |
| `data/repository/` | Repository interfaces and their offline-first implementations |
| `data/local/` | Room database, entities, DAOs, mappers and migrations |
| `data/seed/` | Starter recipes for a new account |
| `data/shopping/` | Shopping list generation from planned meals |
| `data/remote/` | Supabase client and remote data sources |
| `data/sync/` | Upload of local changes, download from the server, background worker |
| `data/auth/` | Sign-in, sign-out and the local data of the signed-in user |

Other folders: `supabase/` holds the SQL migrations and the access-rule tests, `docs/` holds the
project documentation.

## Architecture

**Owner: Codrut Ciulacu**

The app follows the recommended Android architecture: **UI → ViewModel → Repository → data
sources**. Each layer only talks to the one below it.

```
Compose screen  ──collects──►  ViewModel (StateFlow<UiState>)
                                   │ calls
                                   ▼
                     Repository (interface, offline-first)
                       │ reads and writes            │ syncs in the background
                       ▼                             ▼
                 Room database  ◄──── SyncWorker ────►  Supabase
```

- **Screens** are Jetpack Compose with Material 3. They contain no business logic: they show
  state and call ViewModel functions. Screens take callbacks such as `onRecipeClick`, so they do
  not need to know about each other.
- **ViewModels** expose one `StateFlow<XUiState>` per screen, built by combining repository
  Flows (`combine`, `flatMapLatest`) and shared with the `stateInUi` helper in `ui/Flow.kt`.
  Actions run in `viewModelScope`. One-time messages are part of the state and are cleared with
  `onMessageShown()`.
- **Repositories** are interfaces (`RecipeRepository`, `MealPlanRepository`,
  `ShoppingListRepository`, `ReviewRepository`), so ViewModels can be tested with fakes. Results
  that can fail return a sealed type (for example `MealPlanResult.DayInPast`) instead of throwing.
- **Dependency injection** uses Hilt. `SpoonfulApplication` is `@HiltAndroidApp`, ViewModels are
  `@HiltViewModel`, and `di/DatabaseModule` and `di/RepositoryModule` provide the database, DAOs
  and repositories as singletons.
- **Screens and sign-in:** `MainActivity` shows the sign-in screen or the app depending on the
  auth state. `SpoonfulApp` hosts the signed-in screens, the top bar and the bottom bar.
- **Dates** are stored as epoch days (`Long`). The app supports API 24, which has no
  `java.time`, so dates are computed without it (see `localEpochDay`).

## Local caching

**Owner: Stefania Vilcea**

Room is the single source of truth for the UI. Everything the user sees comes from Room Flows, so
the app works fully offline and screens update by themselves when the data changes.

- **Database:** `AppDatabase` (version 5) with tables for recipes, ingredients, planned meals,
  shopping-list check-offs and cached reviews. There is one app-wide instance, provided by Hilt.
- **DAOs** return `Flow`s for reads and use transactions for writes that touch several tables
  (for example a recipe with its ingredients). `@Upsert` is used instead of `REPLACE`, because
  `REPLACE` deletes the row first and would cascade-delete its ingredients and planned meals.
- **Migrations** are written by hand in `Migrations.kt` and checked against the exported schemas
  in `app/schemas/` by `MigrationTest`. There is no destructive fallback, so user data is never
  wiped by an update.
- **Pending changes:** every local write sets `pending_sync = 1` and a newer `updated_at` in the
  same transaction. Deletes are soft (`is_deleted = 1`) until the server has the deletion. A row
  is marked synced only if it was not edited again during the upload.
- **Starter recipes** are seeded for a new account (`data/seed/`) and uploaded like any other
  recipe.
- **Shopping list:** `ShoppingListGenerator` builds the list from the week's planned meals,
  merging equal ingredients and compatible units (g with kg, ml with l). Check-offs are stored
  per item and date range, and an item is unchecked again when the amount it needs changes.
- **Search and filters** run as Room queries over titles and ingredient names, so they work
  offline.

## Networking

**Owner: Cristina Ionescu**

Supabase (Postgres, a REST API and Auth) is the shared copy of the data, used for backup and to
bring the data to other phones. The app talks to it through
[supabase-kt](https://github.com/supabase-community/supabase-kt).

- **Client:** `SupabaseProvider` builds one app-wide client from `SUPABASE_URL` and
  `SUPABASE_ANON_KEY` (copied into `BuildConfig` from `local.properties`).
- **Auth:** email and password sign-in (`SupabaseAuthRepository`). supabase-kt stores the session
  on the phone, so later launches skip sign-in and work offline. Signing out clears the local
  data of that account.
- **Server schema and access rules:** `supabase/migrations/` creates the tables and Row Level
  Security policies: each user only sees and changes their own rows, and public recipes can be
  read by every signed-in user. Requests without a session get nothing. `supabase/tests/rls_tests.sql` checks these rules as two test users. The
  migrations are run in the Supabase SQL editor.
- **Remote data sources** (`data/remote/`) wrap every request in `RemoteResult`, turning network
  and server errors into types the sync code can act on.
- **Sync:** `SyncWorker` (WorkManager) runs when the phone is online. It is requested at app
  start, after sign-in and after every local change, with at most one sync waiting at a time.
  - **Upload:** `PendingChangeUploader` sends the pending rows to Supabase.
  - **Conflicts:** last write wins on `updated_at`, and the server wins a tie. The server
    enforces the same rule with the `keep_newer_version` trigger. When the server's copy wins, it
    is written back into Room.
  - **Download:** after the upload, the user's recipes, meal plan and favorites are downloaded
    into Room, so changes from another phone show up.
  - Failed runs are retried with exponential backoff.

The full data contract (ids, ownership, deletion and conflict rules) is in
[docs/backend-contract.md](docs/backend-contract.md).

## Documentation

| Document | What it covers |
| --- | --- |
| [docs/app-idea.md](docs/app-idea.md) | The app idea and its mobile-computing framing |
| [docs/backend-contract.md](docs/backend-contract.md) | Data contract between Room and Supabase |
| [docs/supabase-setup.md](docs/supabase-setup.md) | Supabase keys, test user and CI secrets |
| [docs/testing.md](docs/testing.md) | How to run the unit and instrumented tests |
| [docs/AI-USE-LOG.md](docs/AI-USE-LOG.md) | Log of AI use during the project |

## Team

| Name | Area |
| --- | --- |
| Codrut Ciulacu | Architecture |
| Stefania Vilcea | Local caching |
| Cristina Ionescu | Networking |
