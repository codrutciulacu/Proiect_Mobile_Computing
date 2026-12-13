# Backend and data contract

Decisions for #21 (remote backend and data contract), #65 (user identity and profile data)
and #63 (recipe reviews).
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
to the server. Reviews (#63) have their own table, [`reviews`](#reviews-63).

### `recipes`

| Column | Type | Room / domain | Notes |
| --- | --- | --- | --- |
| `id` | `text` primary key | `RecipeEntity.id` | UUID generated on the phone, also for starter recipes (random UUID when they are seeded, #25) |
| `owner_id` | `uuid` not null, default `auth.uid()` | – | the Supabase user that owns the row; foreign key to `auth.users(id)` on delete cascade |
| `title` | `text` not null | `title` | |
| `prep_time_minutes` | `int` not null, > 0 | `prepTimeMinutes` | |
| `calories` | `int` not null, >= 0 | `calories` | |
| `instructions` | `text` not null | `instructions` | steps joined with a newline, as in Room |
| `category` | `text` not null | `category` | |
| `rating` | `numeric` 0–5 | `rating` | |
| `is_public` | `boolean` not null, default false | – | lets other users read the recipe: the online catalog, favorites and reviews (#59, #63). Starter recipes are never public |
| `updated_at` | `bigint` not null | `updatedAt` | epoch millis of the last change, set by the phone |
| `is_deleted` | `boolean` not null, default false | `isDeleted` | soft delete |

Primary key `id`. Every recipe, starter recipes included, gets a random UUID on the phone, so the id
is unique across all users and the owner is only a foreign key.

### `ingredients`

| Column | Type | Room / domain | Notes |
| --- | --- | --- | --- |
| `id` | `text` primary key | `IngredientEntity.id` | UUID generated on the phone when the ingredient is created (Room switches from auto-increment to UUID in #25) |
| `owner_id` | `uuid` not null, default `auth.uid()` | – | same owner as the recipe; foreign key to `auth.users(id)` |
| `recipe_id` | `text` not null | `IngredientEntity.recipeId` | references `recipes(id)` on delete cascade |
| `position` | `int` not null, >= 0 | `position` | only for the order in the recipe; a table has no order of its own |
| `name` | `text` not null | `name` | |
| `quantity` | `numeric` null | `quantity` | |
| `unit` | `text` null | `unit` | |

Primary key `id`, the same id as in Room. An ingredient has no own `updated_at` or
`is_deleted`: ingredients always change together with their recipe, which carries the version.
When a recipe is uploaded, its ingredient rows on the server are replaced by the current list.

### `meal_plan_entries`

| Column | Type | Room / domain | Notes |
| --- | --- | --- | --- |
| `id` | `text` primary key | `PlannedMealEntity.id` | UUID generated on the phone |
| `owner_id` | `uuid` not null, default `auth.uid()` | – | foreign key to `auth.users(id)` |
| `epoch_day` | `bigint` not null | `epochDay` | days since 1970-01-01 |
| `slot` | `text` not null, one of `BREAKFAST`, `LUNCH`, `DINNER` | `slot` (`MealSlot`) | |
| `recipe_id` | `text` not null | `recipeId` | references `recipes(id)` on delete cascade; RLS (#51) only allows the user's own recipes |
| `updated_at` | `bigint` not null | `updatedAt` | |
| `is_deleted` | `boolean` not null, default false | `isDeleted` | |

Primary key `id`. One meal per slot: unique `(owner_id, epoch_day, slot)`, the same
rule as the Room index.

### `favorites` (#59)

A favorite belongs to the **user who marks it**, not to the recipe, so a user can favorite their
own recipes and other users' public recipes. In Room it stays the `is_favorite` column of the
cached recipe (#58); the sync maps that column to rows of this table.

| Column | Type | Room / domain | Notes |
| --- | --- | --- | --- |
| `user_id` | `uuid` not null, default `auth.uid()` | – | who marked the favorite |
| `recipe_id` | `text` not null | `RecipeEntity.id` | references `recipes(id)` on delete cascade |
| `is_favorite` | `boolean` not null | `isFavorite` | false = unmarked; kept as a row so the change syncs |
| `updated_at` | `bigint` not null | `favoriteUpdatedAt` | epoch millis of the last mark/unmark, for last-write-wins |

Primary key `(user_id, recipe_id)`. Setting a favorite is idempotent ("set to
true/false", never "toggle"), so a retried upload cannot flip it twice. A user may only add a
favorite for a recipe they own or that is public (enforced by RLS, #51).

**Sync (#59).** In Room the favorite has its own version and pending flag on the recipe row
(`favorite_updated_at`, `favorite_pending`, Room version 4), separate from the recipe's
`updated_at` / `pending_sync`. So marking a favorite does not upload the recipe again, and
cannot win last-write-wins over an edit of the recipe made on another phone. The sync run
uploads favorites after recipes and meals (the recipe must be on the server first), then
downloads the user's favorites after the recipes. A downloaded favorite is written only if the
local one has no change waiting for upload and the server's version is newer. Favorites of
other users' public recipes sync the same way once those recipes are cached in Room
(online catalog, not in M2).

### `profiles` (#65)

| Column | Type | Notes |
| --- | --- | --- |
| `id` | `uuid` primary key, references `auth.users(id)` on delete cascade | one row per user |
| `display_name` | `text` null, 1–50 characters | shown next to reviews; no real name required |

The row is created **by the server** when the account is created (trigger
`create_profile_after_sign_up`, migration `0004`), with a generated name such as `Cook 4f2a9c`
(`Cook ` + the first 6 characters of the user id). Accounts that existed before `0004` got one
when it ran. A screen to change the name can come later; until then everyone has a generated
name. The email is not used as a name: the part before `@` often holds the real name and would
let other users guess the address.

### `reviews` (#63)

A review belongs to its author and points to a recipe. Reviews are **online-only**: they are
written straight to Supabase (submitting needs internet, #64) and the phone keeps a cached copy
of the last list it read (#62). So they have no pending queue, no last-write-wins and no
`is_deleted`.

| Column | Type | Room / domain | Notes |
| --- | --- | --- | --- |
| `id` | `text` primary key | `RemoteReview.id` | UUID generated on the phone, so a retried submit cannot create a second review |
| `recipe_id` | `text` not null | `RemoteReview.recipeId` | references `recipes(id)` on delete cascade |
| `author_id` | `uuid` not null, default `auth.uid()` | `RemoteReview.authorId` | references `profiles(id)` on delete cascade, so the author's name comes in the same request (`*, author:profiles(display_name)`); the app never sends it |
| `rating` | `smallint` not null, 1–5 | `Review.rating` | same rule as the domain `Review` |
| `comment` | `text` not null, 1–1000 characters (trimmed) | `Review.comment` | |
| `created_at` | `bigint` not null | `RemoteReview.createdAt` | epoch millis, **set by the server** (trigger `reviews_set_times`), so the order does not depend on the phone's clock and a review cannot be back-dated |
| `updated_at` | `bigint` not null | `RemoteReview.updatedAt` | set by the server on every edit; `updated_at > created_at` means "edited" |

Unique `(recipe_id, author_id)`: **one review per user per recipe**.

Who can do what (RLS + column grants in `0004_reviews.sql`, tested in `supabase/tests/rls_tests.sql`):

| Action | Allowed when |
| --- | --- |
| Read | the recipe is the user's own or public; the author always sees their own reviews |
| Add | the recipe is public, not deleted and **not the user's own** (no rating your own recipe); the app sends only `id`, `recipe_id`, `rating`, `comment` |
| Edit | only the author, only `rating` and `comment`, and only while the recipe is still public and not deleted |
| Delete | only the author, at any time; the row is removed for good |

Delete is a **hard delete** on purpose, unlike recipes: reviews are not synced from a pending
queue, and the cache (#62) replaces the whole list of a recipe on every refresh, so a deleted
review disappears from other phones anyway. It also lets the user write a new review later.

The recipe's own `rating` column is **not** changed by reviews: the average is computed in the
app from the review list (#64). Updating it on the server would change another user's recipe
and its `updated_at`, which would break last-write-wins for that recipe.

In the app (`data/remote/`): `ReviewRemoteDataSource` with `fetchReviews(recipeId)` (newest
first), `submitReview`, `updateReview` and `deleteReview`. Errors are typed in `RemoteError`:
`RecipeUnavailable` (missing, deleted or not visible recipe), `Forbidden` (own recipe, or not the
author), `Conflict` (already reviewed), `ReviewNotFound`, `InvalidData`, plus the network ones.
`RemoteReview` maps to the domain `Review`; a review without a name shows `Anonymous cook`.

## 4. Rules

### Stable IDs
Every row the phone creates gets its id on the phone (`UUID.randomUUID()`), and the same id is
used in Room and in Supabase. Nothing is remapped after an upload. Ids are unique on their own,
so on the server a row is identified by `id`; `owner_id` only says who owns it. Starter recipes get
a random UUID when they are seeded on the first launch (#25), so they no longer share ids between
users.

### Ownership and identity (#65)
- **Sign-in is required.** On the first launch the app opens a sign-in screen where the user
  creates an account or signs in with **email + password** (Supabase Auth). There is no anonymous
  sign-in, so every row on the server belongs to a real account.
- **Sign in once, then the session stays on the phone.** supabase-kt saves the session (access
  and refresh token) on the device, so later launches skip the sign-in screen and the app works
  offline from Room. The token is refreshed when the network is back; only the first sign-in
  needs internet.
- Every recipe and meal-plan row has `owner_id = auth.uid()`; RLS (#51) lets a user see and change
  only their own rows. Rows with `is_public = true` can also be read (not changed) by other users.
- **The data follows the account.** Signing in after a reinstall or on another phone downloads
  that user's recipes, plan and favorites into Room (#25); on such a phone the starter recipes
  come from the server instead of being seeded again.
- **Sign out** clears the local database and the pending changes of that user, then shows the
  sign-in screen.
- **Stored on the server:** the account email (only in Supabase Auth, needed to sign in), recipes,
  meal plan, favorites, reviews, profile `display_name` (generated, not the real name).
  **Kept only on the phone:** shopping-list checks, ingredient-recognition photos (#61).
  No phone number or real name is collected.
- What it needs: a sign-in screen (create account, sign in, sign out) and email confirmation
  enabled in Supabase. No table changes: every row is already keyed by the user id.

### Deletion
Deletes of recipes, ingredients, meal-plan entries and favorites are **soft**: the row stays with `is_deleted = true` and a new `updated_at`, so the
deletion syncs like any other change and other devices learn about it.

Future improvement (not in M2): a scheduled cleanup that removes rows deleted more than 15 days
ago. A phone that stays offline longer than that would miss the deletion, so it would need a full
refresh instead of a "changed since" sync.

Reviews are the exception: they are deleted for good (see [`reviews`](#reviews-63)).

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
| IDs | text UUID from the phone as the only key, `owner_id` as a foreign key | server auto-increment; local id + remote id; key `(owner_id, id)` | an offline recipe has a stable id at once, so planned meals can point to it before upload; with random UUIDs also for starter recipes and ingredients (#25) the id is unique on its own, so no composite keys are needed |
| Deletion | soft delete (`is_deleted`) | hard delete | a deleted row must still reach other devices; Room already has the column |
| Conflicts | last write wins on `updated_at` | version counter, manual merge | simple and deterministic; Room already bumps `updated_at` on every write (#24) |
| Ingredients | separate `ingredients` table with its own UUID `id`, `recipe_id` as a foreign key, `position` for order; replaced as a list on upload | `jsonb` column in `recipes`; key `(owner_id, recipe_id, position)` | matches the relational model asked for in #50 and allows server-side queries; a unique id per ingredient is simpler once Room uses UUIDs (#25). Cost: a recipe upload writes two tables |
| Meal plan on the server | yes, local-first | phone only | the plan follows the account to another phone; screens still work offline from Room |
| Recipe visibility | private + `is_public` flag | all public | users only see their own data by default; public recipes form the online catalog and can be favorited and reviewed (#59, #63) |
| Favorites | separate `favorites` table per user, `is_favorite` flag | `is_favorite` column on the recipe | a recipe column would let only the owner favorite it, and one user's favorite would show for everyone; a per-user table works for own and public recipes and keeps unmarking syncable |
| Identity | required email + password sign-in (Supabase Auth), session kept on the phone, + `profiles` | anonymous sign-in with a later email upgrade; no auth | every row belongs to a real account, so access control and tracking per account stay simple and the data follows the user to a reinstall or another phone; after the first sign-in the app works offline. Agreed in the review of PR #76. Cost: the first launch needs internet, and the email is stored in Supabase Auth |
| API key | publishable key | legacy anon key | legacy keys are retired in early 2027 |
| Reviews (#63) | own `reviews` table, online-only, one per user per recipe, only on public recipes of others; the author can edit and delete | reviews synced through the pending queue; several reviews per user | issue #64 already says submitting needs internet, so a queue adds work without benefit; rating your own recipe makes no sense |
| Deleting a review | hard delete | soft delete (`is_deleted`) | reviews have no "changed since" sync: the cache reloads the whole list of a recipe, so a soft-deleted row would never be read; the user can review again afterwards |
| Review dates | set by the server | set by the phone | fair order and no back-dating; reviews do not need the phone's clock for last-write-wins |
| Author name | profile created by a trigger with a generated name (`Cook 4f2a9c`) | part of the email before `@`; a name typed by the user at sign-up | nothing personal is shown and every review has a name without a new screen. Cost: names are not friendly until a screen to change them exists |
| Average rating | computed in the app from the reviews | trigger that updates `recipes.rating` | a trigger would change another user's recipe and its version (last-write-wins) |
