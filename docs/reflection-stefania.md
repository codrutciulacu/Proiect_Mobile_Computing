# Prototype reflection: where AI stopped

Fill this in after Part 4, once you have stress-tested your prototype. This is the bridge from Lab 3
to the rest of the course. Be honest and specific; a vague "it works fine" means you did not push
hard enough.

## What AI did well

Where did AI genuinely accelerate you? (screens, sample data, navigation, boilerplate, ...)

- Whith AI it was very fast to make the screens, without having any ideas how our style should look like, whithout any figma project first. We just corrected the color theme of the app, also with the help of AI.
- It was very fast to get our main screens going, without having to think of organizing code, app logic and such. Just the main features of our application.

## What broke when you stressed it

Go through the checks from Part 4 and record what actually happened.

- **Rotate the device:** (did state survive?)
- **Kill and reopen the app:** (was anything saved?)
- **Airplane mode:** (graceful, blank, or crash?)
- **500 items in a list:** (still smooth?)
- **Two people editing the same data:** (any sync or conflict handling?)

## What is missing for production

List what your prototype does not have yet. For each gap, name the lab that will address it.

| Gap in the prototype | Lab that fixes it |
|---|---|
| No separation of UI and logic; state resets | Lab 4 (architecture) |
| No data from a real server | Lab 5 (networking) |
| Nothing is saved on the device | Lab 6 (persistence) |
| Does not work offline; no background sync | Lab 7 (offline-first, WorkManager) |
| Dependencies wired by hand | Lab 8 (dependency injection) |
| No tests; nothing stops a broken change | Lab 9 (testing, CI) |
| No mobile-computing concept beyond a UI | Lab 10 (integrated concept) |

Add any gaps specific to your app that are not in the table above.
- We just added the main app screens, without any screen logic or backend to support it. Only visual for now.

## Update after Milestone 2

In M2 I worked on the local data layer and on some of the screens that use it.

**What I built**
- the Room database, with migrations and a test for each version
- the recipe and meal plan repositories, with search and filters, starter recipes on first launch and tracking of local changes for sync
- the refresh that downloads the recipes and the meal plan from Supabase into Room
- the shopping list generated from the meal plan, with items that can be checked off
- the recipe form for creating and editing recipes, delete with confirmation, and the loading and "not found" states on the recipe detail
- replace and move for planned meals

**Where AI helped**
- the entities, DAOs and migrations, which are a lot of repetitive code
- tests with fake repositories, so I could test the logic of the screens without a phone
- turning the prototype screens into screens that read from Room

**Where I had to decide or correct it**
- the refresh downloads everything every time. The version of a row comes from the phone clock, so a "changed since last time" filter could miss changes from a phone that was offline
- a local change that was not uploaded yet is never overwritten by the refresh
- the starter recipes had the same fixed ids on every phone, so the server refused them for a second user. We agreed as a team to give them random ids
- in that migration I missed a case: a favorite that was already uploaded was not uploaded again for the new id. Cristina found it in the review, and my test did not catch it because it started from the wrong data
- I left "servings" out of the recipe form, because it is not in our model or in the server schema
- a meal can only be moved to an empty slot and never to a past day. These rules stay in the repository, not in the screen

**What is left for M3**
- Hilt for the classes that are still created by hand (#44)
- more unit tests for the recipe and meal plan logic (#36)
- the ingredient recognition from a photo (#30, #31)
- testing the whole flow with Supabase on a phone

## One sentence

In your own words: what is the difference between what AI gave you today and a production app, and why
can AI not simply close that gap for you?

> For now we only have visuals, the production app should have the whole implementation, plus we will need to adjust the user experience to fit our target users. It is a long way to go and, although AI is helping us code faster, we willneed to make decisions and see where the AI logic breaks.

> In M2 the AI was fast at writing the code, but the hard part was the cases around it (a phone that was offline, two phones, old data after an update), and those I had to think of myself and check with tests.
