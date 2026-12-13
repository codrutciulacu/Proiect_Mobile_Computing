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

## Owners

| Section | Owner |
| --- | --- |
| Architecture | Codrut Ciulacu |
| Local caching | Stefania Vilcea |
| Networking | Cristina Ionescu |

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

## Documentation

| Document | What it covers |
| --- | --- |
| [docs/app-idea.md](docs/app-idea.md) | The app idea and its mobile-computing framing |
| [docs/backend-contract.md](docs/backend-contract.md) | Data contract between Room and Supabase |
| [docs/supabase-setup.md](docs/supabase-setup.md) | Supabase keys, test user and CI secrets |
| [docs/testing.md](docs/testing.md) | How to run the unit and instrumented tests |
| [docs/AI-USE-LOG.md](docs/AI-USE-LOG.md) | Log of AI use during the project |

