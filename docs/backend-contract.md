# Backend and data contract

Decisions for #21 (remote backend and data contract) and #65 (user identity and profile data).
The tables themselves are created in #50 and protected in #51.

## 1. Remote backend and configuration

- **Backend:** Supabase (managed Postgres + auto-generated REST API + Auth), one existing project.
- **What a developer needs:** the project URL and the **publishable key**, put in `local.properties`
  as `SUPABASE_URL` and `SUPABASE_ANON_KEY`. Steps in [`supabase-setup.md`](supabase-setup.md).
- **Secrets:** keys are never committed (`local.properties` is git-ignored; CI reads GitHub
  Actions secrets). Secret keys (`sb_secret_...`, legacy `service_role`) never go in the app.

## 2. How the server fits the offline-first app

- Screens always read from Room on the phone, never from Supabase directly.
- A local edit is saved in Room first and marked pending (#24); the sync worker (#26, #27)
  uploads it later. Supabase is the shared copy used for backup and for other devices.
- Only data that has to be shared or backed up goes to the server: recipes, the meal plan and
  a small profile. Shopping-list checks and photos stay on the phone.

## 3. Data contract

Column names on the server are snake_case and match the Room columns where both exist.
Room-only bookkeeping (`pending_sync`, the local ingredient id, shopping-list checks) never goes
to the server. Reviews (#63) get their own table, defined in that issue.

### `recipes`

| Column | Type | Room / domain | Notes |
| --- | --- | --- | --- |
| `owner_id` | `uuid` not null, default `auth.uid()` | – | the Supabase user that owns the row |
| `id` | `text` not null | `RecipeEntity.id` | UUID generated on the phone; starter recipes use `starter-...` |
| `title` | `text` not null | `title` | |
| `prep_time_minutes` | `int` not null, > 0 | `prepTimeMinutes` | |
| `calories` | `int` not null, >= 0 | `calories` | |
| `instructions` | `text` not null | `instructions` | steps joined with a newline, as in Room |
| `category` | `text` not null | `category` | |
| `rating` | `numeric` 0–5 | `rating` | |
| `is_public` | `boolean` not null, default false | – | lets other users read the recipe: the online catalog, favorites and reviews (#59, #63). Starter recipes are never public |
| `updated_at` | `bigint` not null | `updatedAt` | epoch millis of the last change, set by the phone |
| `is_deleted` | `boolean` not null, default false | `isDeleted` | soft delete |

Primary key `(owner_id, id)`. The starter recipes have the same fixed ids on every phone
(`starter-lemon-garlic-pasta`, ...), so `id` alone is not unique across users: two users who both
favorite a starter recipe would otherwise collide on the same row.

### `ingredients`

| Column | Type | Room / domain | Notes |
| --- | --- | --- | --- |
| `owner_id` | `uuid` not null, default `auth.uid()` | – | same owner as the recipe |
| `recipe_id` | `text` not null | `IngredientEntity.recipeId` | `(owner_id, recipe_id)` references `recipes(owner_id, id)` on delete cascade |
| `position` | `int` not null, >= 0 | `position` | order in the recipe |
| `name` | `text` not null | `name` | |
| `quantity` | `numeric` null | `quantity` | |
| `unit` | `text` null | `unit` | |

Primary key `(owner_id, recipe_id, position)`. The local auto-increment `IngredientEntity.id` never leaves
the phone, so no ingredient ids have to be synced. An ingredient has no own `updated_at` or
`is_deleted`: ingredients always change together with their recipe, which carries the version.
When a recipe is uploaded, its ingredient rows on the server are replaced by the current list.

### `meal_plan_entries`

| Column | Type | Room / domain | Notes |
| --- | --- | --- | --- |
| `owner_id` | `uuid` not null, default `auth.uid()` | – | |
| `id` | `text` not null | `PlannedMealEntity.id` | UUID generated on the phone |
| `epoch_day` | `bigint` not null | `epochDay` | days since 1970-01-01 |
| `slot` | `text` not null, one of `BREAKFAST`, `LUNCH`, `DINNER` | `slot` (`MealSlot`) | |
| `recipe_id` | `text` not null | `recipeId` | `(owner_id, recipe_id)` references `recipes(owner_id, id)` on delete cascade, so a plan can only point to the user's own recipes |
| `updated_at` | `bigint` not null | `updatedAt` | |
| `is_deleted` | `boolean` not null, default false | `isDeleted` | |

Primary key `(owner_id, id)`. One meal per slot: unique `(owner_id, epoch_day, slot)`, the same
rule as the Room index.

### `favorites` (#59)

A favorite belongs to the **user who marks it**, not to the recipe, so a user can favorite their
own recipes and other users' public recipes. In Room it stays the `is_favorite` column of the
cached recipe (#58); the sync maps that column to rows of this table.

| Column | Type | Room / domain | Notes |
| --- | --- | --- | --- |
| `user_id` | `uuid` not null, default `auth.uid()` | – | who marked the favorite |
| `recipe_owner_id` | `uuid` not null | – | owner of the recipe |
| `recipe_id` | `text` not null | `RecipeEntity.id` | `(recipe_owner_id, recipe_id)` references `recipes(owner_id, id)` on delete cascade |
| `is_favorite` | `boolean` not null | `isFavorite` | false = unmarked; kept as a row so the change syncs |
| `updated_at` | `bigint` not null | – | epoch millis of the last mark/unmark, for last-write-wins |

Primary key `(user_id, recipe_owner_id, recipe_id)`. Setting a favorite is idempotent ("set to
true/false", never "toggle"), so a retried upload cannot flip it twice. A user may only add a
favorite for a recipe they own or that is public (enforced by RLS, #51).

### `profiles` (#65)

| Column | Type | Notes |
| --- | --- | --- |
| `id` | `uuid` primary key, references `auth.users(id)` on delete cascade | one row per user |
| `display_name` | `text` null | shown next to reviews; no real name required |

The row is created by the app the first time the user sets a display name; until then reviews
show a generic name.

## 4. Rules

### Stable IDs
Every row the phone creates gets its id on the phone (`UUID.randomUUID()`), and the same id is
used in Room and in Supabase. Nothing is remapped after an upload. On the server a row is
identified by `(owner_id, id)`, because starter recipes share fixed ids between users.

### Ownership and identity (#65)
- The app uses **Supabase Auth with anonymous sign-in**: each install gets a real user
  (`auth.uid()`) without a login screen.
- Every recipe and meal-plan row has `owner_id = auth.uid()`; RLS (#51) lets a user see and change
  only their own rows. Rows with `is_public = true` can also be read (not changed) by other users.
- **Stored on the server:** recipes, meal plan, favorites, profile `display_name`.
  **Kept only on the phone:** shopping-list checks, ingredient-recognition photos (#61).
  No email, phone number or real name is collected.
- **An identity belongs to an install, not to a person.** Uninstalling the app or clearing its
  data creates a new anonymous user, and a second phone is a different user; neither sees the
  first user's private data.
- **Next step (after sync):** let a user turn the anonymous account into an email account
  (Supabase keeps the same user id when an email is linked). The data then follows the person to a
  reinstall or another phone. No table changes are needed, because rows are keyed by that id.

### Accounts (proposed, to agree as a team)

Anonymous-only identity is enough to build and test sync, but it does not meet the app's goal:
recipes, the meal plan and favorites are meant to follow the user, and today they are lost on a
reinstall and invisible on a second phone. Proposed design:

1. **Start anonymous.** First launch works at once, also offline; the app signs in anonymously
   when the network is available.
2. **Optional upgrade.** From settings the user creates an account with email + password. The
   app links the email to the current anonymous user (Supabase `updateUser` with an email, then
   email confirmation), so the user id and every row stay the same.
3. **Sign in on another phone or after a reinstall** with the same email. The sync then downloads
   that user's recipes, plan and favorites into Room (#25).
4. **Signing in on a phone that already has anonymous local data:** the app asks whether to keep
   that data (upload it under the signed-in user) or discard it. Conflicts follow the normal
   last-write-wins rule.
5. **Sign out** clears the local database and pending changes of that user, then starts a new
   anonymous session.

What it needs: a small account screen (create account, sign in, sign out), email confirmation
enabled in Supabase, and handling in the repositories for switching users. No table changes:
every row is already keyed by the user id. Not part of an M2 issue yet; it follows once sync works.

### Deletion
Deletes are **soft**: the row stays with `is_deleted = true` and a new `updated_at`, so the
deletion syncs like any other change and other devices learn about it. Rows may be purged later.

### Conflict policy
- **Last write wins** by `updated_at`: when the phone and the server both changed a row, the
  version with the larger `updated_at` is kept.
- **Tie:** the server version wins.
- **Delete vs edit:** treated the same way; the newer action wins, so an edit made after a delete
  brings the recipe back, and a delete made after an edit removes it.
- The rule is a pure function (`resolveConflict(local, remote)`, #26) so it can be unit-tested.
- Known limit: `updated_at` comes from the phone's clock, so a phone with a wrong clock can win
  or lose unfairly. Acceptable for a single-user prototype.

## 5. Decisions and alternatives

| Decision | Chosen | Alternatives | Why |
| --- | --- | --- | --- |
| Backend | Supabase | Firebase, own REST API | Postgres + REST + Auth ready-made; SQL schema kept in the repo; free tier is enough. Cost: depends on an external service |
| IDs | text UUID from the phone, unique per owner `(owner_id, id)` | server auto-increment; local id + remote id; globally unique `id` | an offline recipe has a stable id at once, so planned meals can point to it before upload; the owner is part of the key because starter recipes use the same ids on every phone |
| Deletion | soft delete (`is_deleted`) | hard delete | a deleted row must still reach other devices; Room already has the column |
| Conflicts | last write wins on `updated_at` | version counter, manual merge | simple and deterministic; Room already bumps `updated_at` on every write (#24) |
| Ingredients | separate `ingredients` table keyed by `(owner_id, recipe_id, position)`, replaced as a list on upload | `jsonb` column in `recipes`; table with its own ids | matches the relational model asked for in #50 and allows server-side queries; keying by position avoids syncing local ids. Cost: a recipe upload writes two tables |
| Meal plan on the server | yes, local-first | phone only | server copy is ready for multi-device use once accounts can be linked to an email; screens still work offline from Room |
| Recipe visibility | private + `is_public` flag | all public | users only see their own data by default; public recipes form the online catalog and can be favorited and reviewed (#59, #63) |
| Favorites | separate `favorites` table per user, `is_favorite` flag | `is_favorite` column on the recipe | a recipe column would let only the owner favorite it, and one user's favorite would show for everyone; a per-user table works for own and public recipes and keeps unmarking syncable |
| Identity | anonymous Supabase Auth + `profiles`; email upgrade as the next step | email login from the start; no auth | real `auth.uid()` for RLS and no barrier on first launch, even offline; no personal data stored. Cost: data does not follow a person to another phone until the email upgrade exists |
| API key | publishable key | legacy anon key | legacy keys are retired in early 2027 |
