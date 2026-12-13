# Running the tests

Commands are for PowerShell on Windows (`.\gradlew`); on macOS/Linux use `./gradlew`.

## Unit tests (no emulator)

Run on the computer, in a few seconds. Mappers, error handling, the conflict policy (#26).

```powershell
# all unit tests
.\gradlew testDebugUnitTest

# one test class
.\gradlew testDebugUnitTest --tests "*ConflictPolicyTest"
```

Report: `app/build/reports/tests/testDebugUnitTest/index.html`.

## Instrumented tests (emulator or phone)

Run on Android, so they can use a real Room database (in memory) or Supabase.
Start an emulator first.

```powershell
# all instrumented tests
.\gradlew connectedDebugAndroidTest

# one test class
.\gradlew connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.university.proiect.mobile.computing.data.local.ServerCopyWriterTest"
```

Report: `app/build/reports/androidTests/connected/debug/index.html`.

| Test class | What it checks |
| --- | --- |
| `RecipeDaoTest`, `MealPlanDaoTest`, `MigrationTest` | Room queries and migrations |
| `ServerCopyWriterTest` | server copy written into Room after a conflict the server won (#26) |
| `SupabaseRemoteDataSourceTest` | remote data sources against Supabase; needs a test user, see [supabase-setup.md](supabase-setup.md) |

From Android Studio: right-click a test class or method → **Run**.
