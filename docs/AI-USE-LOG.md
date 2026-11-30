# AI-use log

You are encouraged to use AI throughout this project. In return you keep this log. It is part of
every milestone, not just Lab 3, so keep adding to it all semester. It is quick if you do it as you
work and painful if you reconstruct it later.

The point is not to prove you used AI, or that you did not. The point is to show that you **own** what
you submitted: that you understood what the model produced, judged it, and decided what to keep. In
the defense you must be able to explain and modify any of it.

## How to log

One row per meaningful AI interaction. You do not need to log trivial autocompletions; do log
anything where the model produced a chunk of code or a design decision you accepted or rejected.

| Date | What you were trying to do | What you prompted (short) | What the model produced | What you accepted or rejected, and WHY |
|---|---|---|---|---|
| 2026-10-29 | Set up automated AI use logging rule | How can I set a rule for you to update AI-USE-LOG.md | Created .github/copilot-instructions.md establishing the mandatory logging rule | Accepted; ensures all future AI interactions are automatically tracked and logged per course requirements. |
| 2026-10-29 | Build mock Dashboard/HomeScreen for Spoonful | Start prototyping the app, mock dashboard/homescreen | Created RecipeItem model, RecipeRepository data, HomeScreenView composable with Material 3, bottom nav, accentuated today's meals, and photo-to-meal banner, wired into MainActivity. | Accepted; establishes the core UI architecture and home screen prototype matching the app concept. |
| 2026-10-29 | Apply peachy color palette | Now apply the peachy color back | Updated Color.kt and Theme.kt with the warm peachy primary (`#E27D60`), peach amber, soft teal, and clean light gray/white neutral backgrounds and surfaces (`#F8F9FA` / `#FFFFFF`). | Accepted; provides a modern, clean, bright white/gray or look with a warm inviting peachy accent. |
| 2026-10-29 | Refine card container colors | make the backgorund of photo miau miau and the items in go to favorites not purple please | Updated HomeScreenView.kt to use primary peachy container colors and primary tints for the Photo-to-Meal Scanner card and Go-To Favorites recipe placeholder boxes, removing purple accents. | Accepted; creates a consistent peachy theme across all dashboard components. |
| 2026-10-29 | Build Recipe Page and Navigation Container | Let's make recipe page | Created RecipeScreenView.kt with search and category filtering chips, SpoonfulApp.kt as root navigation container with bottom navigation, and wired into MainActivity. | Accepted; implements the recipe catalog screen and seamless multi-tab navigation. |
| 2026-10-29 | Fix duplicate headers and footers | why do i have 2 headers and 2 footers? | Removed the redundant inner Scaffold, TopAppBar, and NavigationBar from HomeScreenView.kt, letting SpoonfulApp act as the single root app container. | Accepted; eliminates duplicate headers/footers and ensures a single clean layout. |
| 2026-10-29 | Build Meal Planner Screen | let's continue with the next screen in the app-idea.md | Created MealPlannerScreenView.kt supporting daily meal scheduling (Breakfast, Lunch, Dinner), day selection chips, local offline persistence banner, and integrated it into SpoonfulApp.kt. | Accepted; implements the weekly meal planner screen matching app-idea.md. |
| 2026-10-29 | Build Favorites Screen | looks good, let's start the next | Created FavoritesScreenView.kt displaying user-saved favorite recipes with local caching framing, and expanded SpoonfulApp.kt bottom navigation to include Favorites as a dedicated tab. | Accepted; implements the favorites screen matching app-idea.md. |
| 2026-10-29 | Build Shopping List Screen | next one | Created ShoppingListScreenView.kt with interactive check-off items, custom item addition, offline grocery store banner, and wired into SpoonfulApp.kt. | Accepted; implements the shopping list screen matching app-idea.md. |
| 2026-10-29 | Build Recipe Detail Screen | Build the Recipe Detail screen / modal (steps, ingredients, reviews) | Created RecipeDetailScreenView.kt with interactive ingredient check-offs, step completion toggles, community reviews & submission dialog, and wired back-navigation and recipe click handlers across HomeScreenView, RecipeScreenView, MealPlannerScreenView, and FavoritesScreenView in SpoonfulApp.kt. | Accepted; implements the full recipe detail view matching all recipe fields in app-idea.md. |
| 2026-11-30 | Plan my M2 issues into PRs | List my M2 issues, propose an order and group them into a few PRs | Grouped issues by dependency into stacked PRs (Room setup → recipe repository → meal-plan data → recipe screens), with work blocked on teammates left for the last day; one commit per issue | Accepted; the order follows real dependencies (Room before repositories before UI) and I kept the blocked work (ViewModels, remote sync) for when teammates finish. |
| 2026-11-30 | #3 Add Room, KSP and coroutine dependencies | Add Room, KSP and coroutines using the version catalog | Added version-catalog entries for Room 2.8.4, KSP 2.3.14 and coroutines 1.10.2, applied the KSP and Room Gradle plugins, and configured Room's schema export directory | Accepted; checked that debug and release still build. Schema export was kept because we need the JSON schemas to write and test migrations (#9). |
| 2026-11-30 | #5 Add Room entities for recipes and ingredients | Add Room entities for recipes and ingredients with a foreign key and mapping to the domain model | Created RecipeEntity (String id, sync fields updatedAt/pendingSync/isDeleted, isFavorite), IngredientEntity with a CASCADE foreign key, position and optional quantity/unit, the RecipeWithIngredients relation, mappers to/from the domain Recipe, and 5 mapper unit tests | Accepted; cascade delete because an ingredient has no meaning without its recipe. Sync fields added now so the schema needs no migration for #24. Reviews are not mapped because they are cached separately (#62). |
| 2026-11-30 | #6 Add Room entity for planned meals | Add a Room entity for a recipe assigned to a date and meal slot | Created the MealSlot enum and PlannedMeal domain model, PlannedMealEntity with the date stored as epoch day, a unique index on (day, slot), a CASCADE foreign key to recipes and sync fields, plus mappers and 3 unit tests | Accepted; epoch day avoids time zones and java.time on minSdk 24. One recipe per slot (unique index) matches the current planner UI. Planned meals are deleted with their recipe so the planner never shows a missing recipe. |
| 2026-11-30 | #7 Add recipe DAO with reactive reads | Add a recipe DAO with Flow reads, insert/update/delete and title search | Created RecipeDao with Flow reads (all, by id, title search) that hide soft-deleted rows, a transactional upsertWithIngredients, soft delete (markDeleted) and hard delete | Accepted; used @Upsert instead of @Insert(REPLACE) because REPLACE deletes the row first and would cascade-delete ingredients and planned meals. Queries were checked by compiling against a temporary Room database; DAO tests come with the real database in #9. |
| 2026-11-30 | #8 Add meal-plan DAO with reactive reads | Add a meal-plan DAO with Flow reads over a date range, add/update/move/delete and lookup by date and slot | Created MealPlanDao with Flow reads for a day range and for one slot (with the recipe attached via PlannedMealWithRecipe), transactional assign (insert or replace in a slot) and move, soft and hard delete | Accepted after two fixes made during review of the first draft: slots were sorted alphabetically (Breakfast, Dinner, Lunch), now ordered by meal time; and meals whose recipe was soft-deleted are hidden. Move onto an occupied slot returns false so the UI can ask before replacing. |
| 2026-11-30 | #9 Create Room database and versioned migrations | Register entities and DAOs in a Room database with one app-level instance, an explicit version and a non-destructive migration strategy | Created AppDatabase (version 1, schema export, thread-safe singleton, no destructive fallback), Migrations with the written rules for future versions, the exported 1.json schema, and instrumented tests: RecipeDaoTest (6), MealPlanDaoTest (7), MigrationTest (2) | Accepted; all 16 instrumented tests pass on the emulator. Fixed during the run: the schema JSON had to be added to the androidTest assets, a test date was off by 4 days, and Kotlin assert() was replaced with assertTrue because assertions are disabled on Android. Singleton is temporary until Hilt (#67). |
| 2026-12-01 | #10 Implement local recipe repository | Create the recipe repository interface and a Room-backed implementation: Flow reads, writes to Room first, work off the main thread | Created the RecipeRepository interface (offline-first contract in KDoc) and OfflineFirstRecipeRepository: Flow reads mapped to the domain model with flowOn, saves and soft deletes written to Room and marked pending, injectable dispatcher/clock/id generator, plus 6 instrumented tests | Accepted; the interface lets ViewModels (#53) and tests use fakes. Put in a new data/repository package so the old hardcoded RecipeRepository object used by the screens keeps working until #12. Writes are already marked pending because the entity has the field; the full pending-change rules come with #24. |









## Prompts worth remembering

Optionally, keep a few prompts that worked especially well or especially badly, with a note on why.
This is useful for you, and for your team if you are working in one.

-
-
