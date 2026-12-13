# Prototype reflection: where AI stopped

<!-- Fill this in after Part 4, once you have stress-tested your prototype. This is the bridge from Lab 3
to the rest of the course. Be honest and specific; a vague "it works fine" means you did not push
hard enough. -->

## Main user flow and design choices

The main flow in the prototype is:
- browse recipes (search + category filters) -> open a recipe's details (ingredients, steps, reviews, 
favorite)
- in the Meal Planner, pick a day and see its meals -> "assign" fills a slot with a random recipe
- in the Shopping List, check off items or add new ones (the list is fixed, not built from the plan)

We built 6 screens: 5 tabs in one bottom navigation bar (Home, Recipes, Meal Planner, Favorites,
Shopping List) plus a Recipe Detail screen, to ease up our work in the future.

The **trade-off** is that most screens only display data and have no real logic yet. Recipe data
comes from a single in-memory repository with hardcoded data and each screen keeps its own UI state.

## What AI did well

<!-- Where did AI genuinely accelerate you? (screens, sample data, navigation, boilerplate, ...) -->

- generated complete Compose + Material 3 screens and sample data fast
- wired the bottom navigation and opening a recipe's details from Home, Recipes, Meal Planner and
  Favorites
- made fast styling changes

Beside everything good, it also gave us a little headache:
- it introduced a bug (duplicate headers and footers from nested `Scaffold`s) that we had 
to spot and ask it to fix

## What broke when you stressed it

<!-- Go through the checks from Part 4 and record what actually happened. -->

- **Rotate the device:** 
  - all UI state resets, because it is kept only with `remember` (no `rememberSaveable`, no ViewModel)
  - this includes the open tab and recipe, checked items, the selected day and the search text
- **Kill and reopen the app:** 
  - nothing is saved (added shopping items, reviews and plan changes)
- **Airplane mode:** 
  - the app keeps working, only because it has no network at all
  - the "offline" banners (Meal Planner, Shopping List, Favorites, Recipe Detail) promise local
    storage that does not exist yet
- **500 items in a list:** 
  - Recipes, Favorites and Shopping List use `LazyColumn` and stay smooth
  - Home and Recipe Detail use a scrolling `Column`, so long lists there would not scale
- **Two people editing the same data:**
  - each device has its own copy
  - there is no server, sync or conflict handling

## What is missing for production

<!-- List what your prototype does not have yet. For each gap, name the lab that will address it. -->

| Gap in the prototype                                                                       | Lab that fixes it | Status after M2 |
|--------------------------------------------------------------------------------------------|---|---|
| no separation of UI and logic <br/>state resets                                            | Lab 4 (architecture) | in progress (ViewModels, #52–#57) |
| no data from a real server                                                                 | Lab 5 (networking) | done: Supabase backend, remote data sources for recipes, meal plan, reviews and favorites |
| nothing is saved on the device                                                             | Lab 6 (persistence) | done: Room database with migrations |
| does not work offline <br/>no background sync                                              | Lab 7 (offline-first, WorkManager) | mostly done: pending changes, upload with a conflict policy, sync worker; the download into Room (#25) and scheduling (#28) are still open |
| dependencies wired by hand                                                                 | Lab 8 (dependency injection) | still open: Hilt is added but not turned on (#44, M3) |
| no tests <br/>nothing stops a broken change                                                | Lab 9 (testing, CI) | done for the data layer: unit, instrumented and SQL tests, CI on every PR |
| no mobile-computing concept beyond a UI                                                    | Lab 10 (integrated concept) | M3 |
| shopping list is not generated from the meal plan and does not combine quantities or units | Lab 6 (M2) | in progress (#20) |
| meal plan has no rules for an occupied slot or a deleted recipe                            | Lab 6 (M2) | data side done, enforced on the server too (one meal per slot) |
| meal plan is mock data ("assign" picks a random recipe)                                    | Lab 4 / Lab 6 (M2) | data side done, screen in progress (#18) |
| recipe model was designed for display only, not for storage or sync                        | Lab 4 / Lab 6 (M2) | done: stable UUIDs, `updated_at` version, soft delete |
| no user accounts (new, found in M2)                                                        | Lab 5 (M2) | done: email sign-in, session kept on the phone |
| "Photo to meal" is only a banner                                                           | Lab 10 (M3) | M3 |

## Update after Milestone 2

In M2 I took the networking part: the Supabase backend and the sync with the phone.

**What I built**
- the data contract (`docs/backend-contract.md`): tables, ids, ownership, soft delete and the 
conflict rule
- the Supabase database: tables, Row Level Security on every table and an SQL test that checks the 
rules as two users (39/39 pass)
- the remote data sources for recipes, the meal plan, reviews and favorites, with typed errors the 
sync can retry
- email sign-in, with the session kept on the phone so the app works offline after the first sign-in
- upload of pending changes with "last write wins, server wins on a tie", enforced by a trigger in 
the database too
- a WorkManager sync worker that runs only with network and retries with backoff
- an offline cache for reviews and the sync of favorites (their own sync state, so a heart does not 
re-upload the recipe)

**Where AI helped**
- boilerplate: DTOs, mappers, Gradle setup, fake classes for the unit tests
- writing the SQL test for the access rules, which found a real hole

**Where AI stopped and I had to decide or correct it**
- it suggested the legacy anon key; I chose the publishable key, because the legacy keys are retired 
in early 2027
- it first stored ingredients as JSON and the favorite as a column on the recipe; I changed to 
separate tables, because a favorite belongs to a user, not to a recipe
- the first access rules let a user move a favorite onto someone else's private recipe; the SQL test found it
- if the connection dropped between a recipe and its ingredients, the retry was skipped by the 
conflict rule and the ingredients never arrived
- if a session ended without a sign out, the next account on the same phone could see and upload 
the old data; now the phone remembers the last user and clears Room
- it proposed the part of the email before @ as the name next to a review; I rejected it (it often 
shows the real name) and used a generated name
- the code compiled and the happy path worked in all these cases; the problems were in the edge cases,
which I had to think of and test

**What is left for M3**
- turn on Hilt for the classes that are still built by hand
- notifications and permissions for sync, and the "Photo to meal" concept

## One sentence

<!-- In your own words: what is the difference between what AI gave you today and a production app,
and why can AI not simply close that gap for you? -->

> AI gave us the look of the app, but not the decisions behind it (what is stored, where and what 
> happens offline or on conflict). Those decisions depend on our app’s constraints, so we have to 
> make them ourselves and then build the app with AI as a helper, not by letting it take full control.

> In M2 the AI wrote most of the code fast, but every important rule (who can see what, which
> version wins, what happens offline or after a sign out) was a decision I made and then checked with tests.