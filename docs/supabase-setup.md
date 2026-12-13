# Supabase setup

The app talks to one existing Supabase project (#48, #49). Keys are never committed.

## Run the app locally

1. Get the project URL and the **publishable key** (`sb_publishable_...`) from the Supabase
   dashboard: Project Settings → API Keys. Never put a secret key (`sb_secret_...`) or the
   legacy `service_role` key in the app.
2. Add two lines to `local.properties` in the project root (this file is git-ignored):

   ```properties
   SUPABASE_URL=https://<project-ref>.supabase.co
   SUPABASE_ANON_KEY=sb_publishable_...
   ```

3. Sync Gradle and run the app. In a debug build, Logcat (tag `SpoonfulApplication`) shows
   `Supabase reachable, user id ...` when the connection works.

Without these lines the app still builds and runs offline; it just cannot reach the server.

## Why the publishable key

Legacy anon/service_role keys are retired in early 2027, so the app uses the new publishable key.
It is safe in the app only because every table has Row Level Security (#51).

## Sign-in

Users sign in with email and password (#65, #78), so the project has the **Email** provider
enabled (Authentication → Sign In / Providers). **Allow anonymous sign-ins** is turned off, because
every request must come from a signed-in account.

## Remote data source tests

`SupabaseRemoteDataSourceTest` (androidTest, #22, #23) runs the remote data sources against our
Supabase project, signed in as a test user:

1. In the dashboard: Authentication → Users → Add user → Create new user, with
   **Auto Confirm User** checked.
2. Add its email and password to `local.properties`:

   ```properties
   SUPABASE_TEST_EMAIL=...
   SUPABASE_TEST_PASSWORD=...
   ```

3. Start an emulator and run the test from Android Studio or with
   `./gradlew :app:connectedDebugAndroidTest`.

The two values are passed only to the test runner (`testInstrumentationRunnerArguments`), never
compiled into the app. Without them the test is skipped. It deletes the recipes it creates.

## CI

The GitHub Actions build reads `SUPABASE_URL` and `SUPABASE_ANON_KEY` from repository secrets
(Settings → Secrets and variables → Actions). If the secrets are missing the build still passes,
with empty values.
