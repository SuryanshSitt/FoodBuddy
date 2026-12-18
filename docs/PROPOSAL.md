Pantry Stock & Meal Planner

Project proposal for a Spring Boot application

A home cook chooses a recipe and enters the number of people eating. The application calculates how much of each ingredient the meal needs, checks the pantry, and shows any shortage. When the cook confirms, it deducts the ingredients from the appropriate grocery batches.

## Business requirements

| **Outcome** | **How the project will demonstrate it** |
| --- | --- |
| BR1. Plan the right quantity | A cook can change a meal from two people to four and see every ingredient quantity update before cooking. |
| BR2. Know what is on hand | Separate purchases keep their quantities and expiry dates. The cook can see usable stock and the exact amount missing. |
| BR3. Use groceries efficiently | When several eligible batches exist, the app draws from the earliest expiry first. Later suggestions can highlight meals using soon-to-expire groceries. |
| BR4. Trust the pantry balance | Previewing a meal leaves stock untouched. A confirmed meal consumes all required ingredients together. |
| BR5. Plan ahead as needs grow | Later releases can combine several meals into one shopping list, explain waste, and support a shared household. |
| BR6. Track personal intake | See protein, carbohydrate, and fat for a dish and compare portions actually eaten with personal daily targets. |

## Proposed scope

Deliver a single-user local application with PostgreSQL. The first release covers groceries, recipes, people selection, availability, cooking, dish macronutrient profiles, a personal intake diary, and daily nutrient goals. One person represents one recipe serving. Weekly planning, accounts, reports, and integrations are optional later increments.

# Functional requirements for the first release

**FR1. Register ingredients.  **Give each ingredient a catalog ID and a fixed unit of grams, millilitres, or pieces. Purchases and recipe lines reference that same ID. Preparation notes belong in recipe instructions.

**FR2. Receive groceries.  **Record each purchase separately with a positive quantity, received date, and optional expiry. Show batch balances and usable totals. Label undated batches. Require whole pieces for count-based stock.

**FR3. Save a recipe.  **Capture its title, positive whole-number base serving count, ingredient quantities, and optional instructions. Each ingredient appears once per recipe and has a positive amount.

**FR4. Choose the number of people.  **Default the selector to the recipe’s base servings. Accept a positive whole number. When it changes, refresh requirements, available quantities, shortages, and proposed batch deductions. Reject zero, negative, or fractional headcounts. Preserve the saved recipe.

**FR5. Scale each ingredient.  **Multiply its base quantity by selected people and divide by base servings. Use decimal arithmetic. Round mass or volume upward once to 0.001 base units. If scaling requires half an egg, explain why confirmation is blocked and let the cook change the headcount.

**FR6. Preview availability.  **Calculate each shortage as the larger of zero and required minus usable. Use positive balances through their entered expiry date in local time. Sort eligible dated stock by earliest expiry, then batch ID, with undated stock last. Draw across batches as needed.

**FR7. Confirm cooking.  **Use the selected headcount to recalculate against current stock. Return the quantities and batches consumed. A shortage returns HTTP 409 and preserves every balance. Closing or changing a preview has no stock effect.

# Dish nutrition and personal goals

**FR8. Add a dish’s macronutrient profile.  **Enter protein, carbohydrate, and fat in grams for the full recipe at its saved base serving count. Accept nonnegative decimals, including an explicit zero. An incomplete profile is marked incomplete and can be completed later.

**FR9. Show nutrition at three scales.  **Recipe details show the base dish, one serving, and the selected number of people. Divide each base total by base servings, then multiply by selected servings. Editing the headcount updates the preview. Display to one decimal place and retain precision for totals.

**FR10. Record a portion eaten.  **From a dish with complete nutrition, choose “Log portion,” enter a positive serving quantity (including a half serving), and select a consumption date. Save a snapshot of the serving size and macros. A group cooking confirmation updates the pantry only.

**FR11. Set daily nutrient goals.  **The local profile accepts an optional positive daily target in grams for each macro. Save goals with an effective date. A later change applies from that date forward, preserving earlier daily comparisons.

**FR12. Review and correct intake.  **Open a profile date to see meals eaten, total grams, and progress for each macro. Show grams remaining or above goal. When a goal is unset, show intake with an option to set it. Allow a portion to be corrected or removed and recalculate that date.

# Use cases and acceptance scenarios

Scenarios describe the first release. The local cook performs each action. Example nutrition values and goals are illustrative user entries.

## Pantry and recipes

**UC01. Register an ingredient.  **Enter rice with grams as its fixed unit. Rice becomes selectable for both grocery receipts and recipes.

**UC02. Receive separate purchases.  **Enter 150 g of rice expiring on 12 December and 500 g expiring on 20 December. The pantry displays two batches totaling 650 g before either expiry.

**UC03. Reject an invalid receipt.  **Submit a purchase of −100 g or a count of 1.5 eggs. The app identifies the invalid quantity and creates no batch.

**UC04. Check usable stock.  **On 13 December, inspect the two untouched rice purchases and another undated 50 g batch. Usable rice totals 550 g. The expired 150 g is excluded and the undated batch is labeled.

**UC05. Save a base recipe.  **Save rice and peas for two with 200 g rice and 100 g peas. The recipe references both catalog ingredients and defaults to two people.

## Meal size and cooking

**UC06. Scale the meal.  **Using the two-person recipe, select one person, then four. Requirements change from 100 g rice and 50 g peas to 400 g and 200 g. The original recipe still serves two.

**UC07. Correct an invalid headcount.  **Enter zero, then change it to three. Zero is rejected. Three people require 300 g rice and 150 g peas.

**UC08. Handle an indivisible ingredient.  **Scale a recipe that uses one egg for two people down to one person. The preview flags half an egg and asks for a compatible headcount before confirmation.

**UC09. Preview a shortage.  **With 650 g rice and 250 g peas available, preview six people. The app requests 600 g rice and 300 g peas and shows a 50 g pea shortage. Attempting to cook preserves both balances.

**UC10. Confirm a meal for four.  **On 10 December, use the same stock and confirm four servings. The app uses all 150 g from the earlier rice batch, 250 g from the later batch, and 200 g peas. Remaining stock is 250 g rice and 50 g peas.

## Dish nutrition and intake

**UC11. Enter a dish profile.  **For a two-serving dish, enter 20 g protein, 80 g carbohydrate, and 12 g fat. The recipe saves all three values as totals for the base dish.

**UC12. Complete missing nutrition.  **Save a dish with fat blank. Later enter an explicit 0 g of fat. The blank is marked unknown and blocks nutrition logging. The explicit zero completes the profile when the other two values are present.

**UC13. View macros by meal size.  **Open the dish from scenario 11 and select four people. One serving shows 10 g protein, 40 g carbohydrate, and 6 g fat. The four-person dish shows 40 g, 160 g, and 24 g respectively.

**UC14. Record a personal portion.  **Cook four servings and log 1.5 servings eaten by the profile owner. The diary gains 15 g protein, 60 g carbohydrate, and 9 g fat. Logging adds no second pantry deduction.

**UC15. Preserve a past meal.  **After logging the portion, edit the base dish’s protein from 20 g to 24 g. The existing entry retains 15 g protein. A newly logged 1.5-serving portion contributes 18 g.

## Profile and daily goals

**UC16. Set daily goals.  **Enter daily targets of 60 g protein, 200 g carbohydrate, and 50 g fat effective today. The profile shows each target with its unit and start date.

**UC17. Review daily progress.  **Open the date containing only the 1.5-serving entry from scenario 14. The profile shows 15 of 60 g protein, 60 of 200 g carbohydrate, and 9 of 50 g fat. Remaining amounts are 45 g, 140 g, and 41 g.

**UC18. Correct a diary entry.  **Change the original 1.5-serving entry to one serving, then remove it. Using its saved nutrition values, the entry changes to 10 g, 40 g, and 6 g. Removal subtracts those amounts from that day.

**UC19. Review an exceeded or unset goal.  **With 65 g protein consumed against a 60 g target, leave the fat goal unset. The profile shows 5 g above the protein target and displays fat consumed without a progress percentage.

**UC20. Change a goal for a later day.  **Set a 70 g protein goal effective tomorrow and reopen today’s profile. Today still uses 60 g. Tomorrow uses 70 g and sums only entries dated tomorrow.

# Architecture and implementation

Use one Spring Boot application and one PostgreSQL database. Organize Java code by feature. Spring Web controllers handle HTTP, Bean Validation checks inputs, services enforce business rules, and Spring Data JPA repositories load or save records. Flyway manages schema changes.

| **Package** | **Responsibility** | **First-release operations** |
| --- | --- | --- |
| inventory | Ingredient identity, batches, expiry eligibility, and allocation. | POST /ingredients POST /stock/batches GET /stock |
| recipes | Recipe definitions, base servings, ingredient lines, and the scaling calculation. | POST /recipes GET /recipes/{id} |
| cooking | Preview and confirm using the same scaling and allocation logic. Confirm owns the database transaction. | GET /recipes/{id}/availability?people=4 POST /recipes/{id}/cook with people = 4 |

## Data and design decisions

Start with ingredient, stock_batch, recipe, and recipe_ingredient. Use generated IDs and foreign keys, one ingredient line per recipe, positive recipe quantities, and a database check for nonnegative batch balances. Store expiry and receipt dates as calendar dates and event timestamps as instants. Add dish_macros keyed by recipe, a local profile, dated nutrient goals, and intake entries containing portions and nutrient snapshots.

Keep serving arithmetic and batch selection in plain Java so tests can supply a business date and known balances. The controller passes the requested headcount. The backend calculates the deduction. This keeps preview and confirmation consistent across clients.

## Build order and first-release acceptance

Implement pantry receipts first, then recipe creation and headcount preview, then transactional cooking. A reviewer must be able to start with a fresh database and reproduce the 20 acceptance scenarios using an HTTP collection or a simple UI. Test expiry ordering, scaling, fractional pieces, shortages, successful deduction, and rollback after a simulated failure. Implement nutrition entry and personal logging after the pantry workflow. Test per-serving math, diary corrections, and effective-dated goals.

**Nutrition module.  **Support saving recipe macros, reading scaled values, managing profile goals, and adding, editing, or removing dated intake entries. Aggregate diary snapshots by profile and local date.

# Non-functional requirements

**NFR1. Integrity and atomicity.  **Keep batch balances nonnegative. Verify and deduct all ingredients in one transaction. Once history exists, include session creation and movement records in that same transaction. A failure after the first deduction must restore every balance.

**NFR2. Usability and precision.  **Display the selected headcount, base unit, and required, available, and missing amounts. Give a specific correction for invalid counts and fractional pieces. Use NUMERIC(16,3) for normalized quantities and reject inputs outside the supported precision.

**NFR3. Testability and operations.  **Use environment-based database settings, repeatable migrations, a health endpoint, and structured errors with request IDs. CI compiles, migrates a fresh database, runs unit and PostgreSQL integration tests, and packages the application.

**NFR4. Performance target for the expanded catalog.  **Page inventory and history, and bulk-load availability for cookable recipe searches. Proposed benchmark: a ten-ingredient preview within 500 ms at the 95th percentile with 10,000 seeded batches. Record hardware and observed results.

**NFR5. Concurrent cooking in shared households.  **At PostgreSQL read-committed isolation, every stock writer locks the affected ingredient rows in ascending ID order before reading balances. This also works when an ingredient has no batches. Previews can read without write locks. Test two cooks competing for the last portion.

**NFR6. Retry and edit safety in shared use.  **Reserve a unique household/request key in the transaction using a conflict-aware insert. Return the original result for a matching request fingerprint, reject a different payload, and roll back the reservation on failure. Lock the recipe consistently with its lines during edits and confirmation. Reject a changed recipe revision.

**NFR7. Household access control.  **Use Spring Security, server-side membership checks, and scoped roles. Record who changed stock. Test that a member of another household cannot read or alter a batch by supplying its ID.

**NFR8. Nutrition integrity and privacy.  **Sum unrounded diary values before formatting daily totals. Test that recipe edits preserve diary snapshots and that cooking alone creates no intake entry. In shared households, restrict diary and goal access to the profile owner.

# Future Plans

| **Capability** | **User action and expected outcome** |
| --- | --- |
| Unit conversion | Enter purchases in kg or L and convert to g or ml. Reject incompatible dimensions or unrepresentable amounts. Keep the ingredient’s base unit fixed after use. |
| Pantry history | Review a cooking receipt, correct a count with a reason, or discard expired stock. Seed opening movements from existing balances. Keep past entries and depleted batches available for review. |
| Weekly meal planning | Schedule meals with a date, slot, and number of people. Project stock in chronological order, with stable ordering for ties and expiry evaluated on each cooking day. Scheduling consumes no stock. Link a cooked plan item to its session. |
| Shopping list | Aggregate shortages while preserving manual edits. Two meals needing 300 g of rice each with 400 g usable produce a 200 g suggestion. Receive the quantity actually purchased as a new batch. |
| Suggestions and reports | Find cookable meals using ingredients expiring today through the next three days, inclusive. Explain the matching ingredients. Summarize waste from recorded discards. |
| Shared households | An owner invites members. Members plan and cook against one pantry. Track the actor on each stock change and enforce household access. |
| Expiry reminders | Notify a household according to its local date. Track delivery and handle retries so a reminder appears once. |
| Barcode lookup | Scan a product to prefill an ingredient. Offer manual entry when a code is unknown or the provider is unavailable. |
| Optional AI assistance | Generate meal ideas from available ingredients. Check each suggestion through the same inventory preview before offering confirmation. |

# Data model for the extensions

Add tables as their features are introduced. When household support arrives, associate existing records with the original household.

| **Entity** | **Fields and rules** |
| --- | --- |
| household | id, name, timezone. Introduce on household rollout and associate existing records with the original household. |
| ingredient | id, household_id, name, normalized_name, dimension, base_unit. Unique household and normalized name. Lock dimension/base unit after first use. |
| stock_batch | id, ingredient_id, received_on, expires_on, remaining_qty. Many batches per ingredient. Database check remaining_qty >= 0. |
| stock_movement | id, batch_id, kind, delta_qty, reason, cooking_session_id, created_at. Append-only. Cooking deductions reference their session. Receipts are positive. Discards and cooking are negative. |
| recipe | id, household_id, title, base_servings, instructions, revision. Update recipe and lines together. Increment revision on any change. |
| recipe_ingredient | recipe_id, ingredient_id, qty_base. Unique recipe/ingredient pair. Require positive amount in the ingredient’s base unit. |
| cooking_session | id, household_id, recipe_id, recipe_revision, title_snapshot, servings, request_key, created_at. Unique household/request_key. Save a fingerprint of the request for retry checks. |
| cooking_session_line | session_id, ingredient_id, ingredient_name_snapshot, base_unit, required_qty. Historical requirements. Actual batch consumption is available through movements. |
| planned_meal | id, household_id, recipe_id, servings, meal_date, slot, status, cooking_session_id. A completed plan item links to one session. Define a stable order for meals in the same slot. |
| shopping_item | id, household_id, ingredient_id, proposed_qty, user_qty, checked. Keep user edits distinct from the calculated proposal. |

Derive batch ownership through its ingredient. Enforce same-household references, using composite foreign keys where appropriate. Index batches by ingredient, expiry, received date, and ID. In the extended allocation rule, resolve equal expiries by received date, then batch ID.

Index movements by batch and timestamp. Reconcile each batch balance with the sum of its movements in integration tests. Preserve referenced ingredients and recipes for history and add archiving when needed.
