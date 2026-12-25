# Pantry and Meal Planner Implementation Plan

## 1. Project Summary

Pantry and Meal Planner is a Spring Boot and PostgreSQL application that helps a household:

- Record groceries as separate purchases with quantities and expiry dates.
- Register reusable ingredients and recipes.
- Scale recipe quantities for a chosen number of people.
- Preview pantry availability and proposed batch deductions.
- Confirm cooking with an atomic, concurrency-safe stock update.
- Store dish macronutrients and personal intake entries.
- Set effective-dated daily nutrition goals.
- Share basic pantry, recipe, and planning operations within a household.

The source proposal is `docs/PROPOSAL.md` (original: `Pantry-Meal-Planner-Proposal (1).docx`).

## 2. Confirmed Delivery Decisions

| Decision | Chosen direction |
|---|---|
| User interface | React/TypeScript with a Spring Boot REST API |
| Household scope | Include basic household support in the first release |
| Database strategy | H2 for local development; PostgreSQL for integration tests and final validation |
| Runtime database | PostgreSQL is the production target |
| Project stage | Foundation exists as a Spring Boot 4.2 / Java 21 Maven application |

## 3. Implementation Principles

1. Use feature-oriented Java packages rather than technical package-only organization.
2. Keep recipe scaling and batch allocation in plain Java business classes.
3. Pass the requested headcount to the backend; never calculate authoritative deductions in the UI.
4. Keep preview and confirmation on the same calculation and allocation logic.
5. Make every confirm-cooking operation a database transaction.
6. Store quantities in `BigDecimal` and database `NUMERIC(16,3)`.
7. Use Flyway for every database schema change.
8. Keep diary nutrition snapshots immutable after cooking or logging.
9. Enforce household ownership on every read and mutation.
10. Return structured API errors with request IDs and field-level validation details.

## 4. Technology Stack

### Backend

- Java 21
- Spring Boot 4.2
- Spring Web MVC
- Spring Data JPA
- Bean Validation
- Spring Security
- Flyway
- PostgreSQL
- H2 for local development
- JUnit 5 and Spring test support
- Maven

### Frontend

- React
- TypeScript
- A component library selected during Phase 2
- REST API client with typed response models
- React state management or server-state caching selected during Phase 2

### Operations

- Environment-based database configuration
- Docker Compose for optional PostgreSQL development
- Health endpoint
- Maven CI build
- PostgreSQL migration and integration-test job

## 5. First-Release Scope

### Included

- Ingredient catalog
- Separate grocery batches
- Expiry and usable-stock calculation
- Recipe creation and editing
- Recipe scaling and people selector
- Availability preview
- Atomic cooking confirmation
- Batch consumption in earliest-expiry-first order
- Dish macronutrient profiles
- Personal portion diary
- Effective-dated nutrient goals
- Diary correction and removal
- Basic household membership and role checks
- Stock change actor tracking
- React screens for the complete core workflow

### Deferred

- Unit conversion
- Pantry history UI and manual corrections
- Weekly meal planning
- Shopping-list management
- Recipe suggestions and waste reports
- Expiry notifications
- Barcode lookup
- Optional AI assistance
- Advanced household invitations and external account federation

## 6. Delivery Phases

## Phase 0: Foundation and project setup

**Goal:** Establish repeatable backend, database, test, and frontend development environments.

### Backend work

- Replace placeholder application properties with environment-based configuration.
- Configure H2 for local development and PostgreSQL for test/runtime profiles.
- Add PostgreSQL and Flyway configuration.
- Define REST validation, structured error, and request-ID conventions.
- Add health, liveness, and readiness endpoints.
- Configure test database migration behavior.
- Add baseline logging and a standard security configuration.

### Frontend work

- Create the React/TypeScript application.
- Configure the API client and environment variables.
- Define the application shell, routing, and shared form/error components.
- Add API types matching backend DTO contracts.

### Deliverables

- Repeatable `mvn` build.
- Local H2 startup.
- Optional PostgreSQL Docker setup.
- Successful fresh-database migration.
- CI-compatible test command.

**Exit criteria:** A developer can start the backend and frontend locally and run migrations and tests from a clean state.

## Phase 1: Domain model and household foundation

**Goal:** Create the core entities and security boundaries required by every later feature.

### Domain entities

- `household`
- `household_member`
- `ingredient`
- `stock_batch`
- `stock_movement`
- `recipe`
- `recipe_ingredient`
- `dish_macro`
- `profile`
- `nutrient_goal`
- `intake_entry`
- `cooking_session`
- `cooking_session_line`

### Entity rules

- Every first-release record belongs to a household or profile.
- Ingredient names are unique within a household after normalization.
- Ingredient dimensions and base units are fixed after use.
- Batch balances cannot be negative.
- One recipe can contain an ingredient only once.
- Recipe quantities must be positive.
- Recipe edits use optimistic or explicit revision control.
- Diary entries contain a nutrient snapshot, not live recipe references.
- Movement records are append-only.

### Core package structure

```text
com.example.foodbuddy
  household/
  inventory/
  recipe/
  cooking/
  nutrition/
  profile/
  shared/
    api/
    validation/
    arithmetic/
    security/
```

### Household baseline

- Create a household and owner profile.
- Invite or add a basic member for the MVP.
- Assign owner/member roles.
- Restrict every household-scoped repository and service operation.
- Store stock actor identity when a batch or movement is created.
- Reject cross-household access even if an entity ID is supplied.

**Exit criteria:** Household-scoped entities and authorization rules are migrated and unit-tested.

## Phase 2: Inventory and ingredient catalog

**Goal:** Deliver reliable grocery registration and stock visibility.

### Backend operations

- `POST /ingredients`
- `GET /ingredients`
- `GET /ingredients/{ingredientId}`
- `POST /stock/batches`
- `GET /stock`
- `GET /stock/batches`
- `GET /stock/batches/{batchId}`

### Validation

- Names are required.
- Units are fixed as grams, millilitres, or pieces.
- Piece stock quantity must use a whole number.
- Mass and volume quantities accept supported decimal precision.
- Batch quantities must be positive.
- Receipt and expiry values use calendar dates.
- Undated expiry batches are valid and display as undated.

### UI

- Ingredient registration screen.
- Grocery receipt screen.
- Pantry list with batch balances.
- Expired, dated, and undated stock presentation.
- Useful stock total and inventory status.

### Acceptance coverage

- UC01: register rice in grams.
- UC02: receive separate batches.
- UC03: reject negative mass and fractional pieces.
- UC04: exclude expired batches and include undated stock.

**Exit criteria:** The catalog and pantry reproduce UC01-UC04 and pass negative and boundary tests.

## Phase 3: Recipes and serving scaling

**Goal:** Allow recipe creation and reliable quantity previews.

### Backend operations

- `POST /recipes`
- `GET /recipes`
- `GET /recipes/{recipeId}`
- `PUT /recipes/{recipeId}`
- `DELETE /recipes/{recipeId}` only if the domain policy permits
- `GET /recipes/{recipeId}/availability?people=4`

### Recipe rules

- Base serving count is a positive whole number.
- Every recipe ingredient has a positive amount.
- Each ingredient appears once per recipe.
- Instructions are optional.
- Fractional mass or volume requirements are rounded upward once to 0.001.
- Count-based scaling blocks confirmation when the calculated quantity is not a whole piece.
- Invalid headcounts return a field-specific validation response.
- Preview data never mutates stock.

### Scaling result

For each ingredient:

- Base quantity
- Selected people
- Required quantity
- Usable quantity
- Missing quantity
- Proposed batch deductions
- Count-based compatibility warning

### UI

- Recipe list and details.
- Recipe editor with ingredient lines.
- People selector.
- Required, available, and shortage columns.
- Proposed batch deduction details.
- Fractional-piece warning and suggested headcount correction.

### Acceptance coverage

- UC05: save a two-serving recipe.
- UC06: scale from two to one and four people.
- UC07: reject headcount zero and accept a valid revised value.
- UC08: block an egg recipe for a non-compatible headcount.
- UC09: preview a pea shortage without changing stock.

**Exit criteria:** Scaling, rounding, fractional pieces, and shortage previews pass UC05-UC09.

## Phase 4: Batch allocation and transactional cooking

**Goal:** Convert a preview into an atomic stock transaction.

### Backend operation

- `POST /recipes/{recipeId}/cook`

### Request

```json
{
  "people": 4,
  "requestKey": "client-generated-request-key"
}
```

### Confirmation rules

- Recalculate requirements against current stock.
- Lock affected ingredient rows in ascending ingredient ID order.
- Select eligible dated batches first by earliest expiry, then batch ID.
- Place undated stock last.
- Return HTTP 409 if any ingredient is short.
- Deduct every ingredient and movement in one transaction.
- Create one cooking session and session lines.
- Return all consumed batches and quantities.
- Preserve balances when stock deduction, movement, or session creation fails.
- Provide idempotency through a household/request key.
- Reject an existing key with a mismatched request fingerprint.
- Return the original result for an identical retry.

### Concurrency rules

- Use PostgreSQL read-committed isolation.
- Lock affected ingredient rows before reading batch balances.
- Preview may remain a read-only operation.
- Test competing cooks for the last available stock.

### UI

- Confirm button is disabled for shortages.
- Fractional-piece incompatibilities prevent confirmation.
- Success screen lists consumed batches and remaining stock.
- Conflict screen preserves the latest stock view.
- Retry uses a stable request key.

### Acceptance coverage

- UC10: consume 150 g and 250 g rice plus 200 g peas.
- NFR1: simulate failure after an initial deduction.
- NFR5: two cooks compete for the final quantity.
- NFR6: retry and mismatched request key behavior.

**Exit criteria:** UC10 and rollback/concurrency tests pass in PostgreSQL.

## Phase 5: Nutrition profiles and intake diary

**Goal:** Track dish macros and personal intake.

### Backend operations

- `PUT /recipes/{recipeId}/macros`
- `GET /recipes/{recipeId}/macros`
- `GET /profiles/me`
- `PUT /profiles/me/nutrient-goals`
- `POST /intake`
- `GET /intake?date=YYYY-MM-DD`
- `PUT /intake/{intakeId}`
- `DELETE /intake/{intakeId}`

### Dish macro rules

- Protein, carbohydrate, and fat are nonnegative decimals.
- A blank value means unknown.
- An explicit zero completes a macro value.
- A complete profile requires all three macros.
- A complete profile blocks logging until all values exist.
- Base macro totals belong to the saved base serving count.
- One serving is base total divided by base servings.
- Selected meal totals use selected servings.
- Display totals to one decimal place while preserving unrounded values.

### Intake rules

- Portion quantities are positive decimals, including half servings.
- Consumption date is a local calendar date.
- Save a serving-size and macro snapshot.
- Cooking confirmation never creates an intake entry.
- Editing recipe macros does not alter prior snapshots.
- Correcting or deleting an entry recalculates its date.

### Diary rules

- Sum unrounded snapshot values.
- Format final totals to one decimal place.
- Goals are effective-dated.
- A later effective goal preserves past comparisons.
- An unset goal shows consumed grams without a progress percentage.

### UI

- Dish macro editor.
- Base, one-serving, and selected-serving nutrition display.
- Portion logging dialog.
- Daily diary view.
- Edit/remove portion actions.
- Remaining or exceeded goal indicators.

### Acceptance coverage

- UC11-UC15: macro entry, incomplete profile, scaling, logging, and snapshot preservation.
- UC16-UC20: goals, daily progress, correction, unset goals, and effective dates.

**Exit criteria:** Nutrition and diary behavior pass UC11-UC20 in PostgreSQL.

## Phase 6: React workflow integration

**Goal:** Present the complete MVP as a usable household application.

### Screens

- Sign-in/profile entry
- Household overview
- Ingredient registration
- Pantry stock and batches
- Recipe list
- Recipe editor
- Recipe availability and cooking
- Dish nutrition
- Intake logging
- Daily diary
- Daily goals

### UX requirements

- Preserve entered values after API validation errors.
- Separate required, usable, missing, and consumed quantities.
- Show explicit units for every amount.
- Confirm stock changes before continuing.
- Clearly distinguish preview and confirmed state.
- Prevent confirmation for shortages or incompatible piece quantities.
- Use optimistic UI only after server confirmation.
- Surface request IDs with errors for support and troubleshooting.

**Exit criteria:** A reviewer can execute every first-release scenario through the React UI and/or a documented HTTP collection.

## Phase 7: Hardening, concurrency, privacy, and performance

**Goal:** Satisfy the non-functional requirements before release.

### Integrity

- Database nonnegative batch constraints.
- Transactional cooking and movement records.
- Concurrency tests.
- Retry key tests.
- Household boundary tests.
- Recipe revision and edit locking tests.

### Precision

- Numeric column verification.
- Supported precision rejection.
- Scaling unit tests.
- Unrounded diary aggregation tests.

### Privacy

- Server-side household membership checks.
- Profile owner-only diary and goal access.
- No access to another household's batch or recipe by guessed IDs.

### Performance

- Page inventory and history endpoints.
- Add indexes for stock expiry and movement lookups.
- Add batch allocation query optimization.
- Measure a ten-ingredient preview with 10,000 batches.
- Target 500 ms at the 95th percentile.
- Record hardware, dataset, query count, and observed metrics.

### Operations

- CI compile and migration.
- PostgreSQL integration-test database.
- Unit and integration test reporting.
- Packaged application artifact.
- Environment documentation.
- Health endpoint and structured logs.

**Exit criteria:** Release gates pass and benchmarks are documented.

## 7. Data Model

## Core first-release tables

| Table | Key fields |
|---|---|
| `household` | ID, name, timezone |
| `household_member` | household ID, profile ID, role |
| `ingredient` | ID, household ID, name, normalized name, base unit |
| `stock_batch` | ID, ingredient ID, received date, expiry date, remaining quantity |
| `stock_movement` | ID, batch ID, kind, quantity, reason, cooking session ID, actor, timestamp |
| `recipe` | ID, household ID, title, base servings, instructions, revision |
| `recipe_ingredient` | recipe ID, ingredient ID, base quantity |
| `dish_macro` | recipe ID, protein, carbohydrate, fat |
| `profile` | ID, household ID, display name |
| `nutrient_goal` | profile ID, protein target, carbohydrate target, fat target, effective date |
| `intake_entry` | profile ID, consumption date, portions, snapshot protein, snapshot carbohydrate, snapshot fat |
| `cooking_session` | ID, household ID, recipe ID, revision, title snapshot, servings, request key, fingerprint, created timestamp |
| `cooking_session_line` | session ID, ingredient snapshot, base unit, required quantity |

## Important constraints

- Foreign keys enforce valid references.
- A stock batch cannot have a negative balance.
- Recipe ingredient pairs are unique.
- Recipe quantities are positive.
- Household-scoped entity references must belong to the same household.
- A request key is unique per household.
- Intake macros are snapshots and not calculated live.
- Stock movements are append-only.

## 8. API Contract Summary

| Area | Operations |
|---|---|
| Ingredients | Register, list, and retrieve ingredients |
| Stock | Receive batches and list batch balances |
| Recipes | Create, edit, list, and retrieve recipes |
| Availability | Preview requirement, usable, missing, and planned deductions |
| Cooking | Confirm cooking and return consumed stock |
| Nutrition | Save and read dish macros |
| Profile | Read profile and save effective-dated goals |
| Intake | Create, read, edit, and remove dated portions |
| Household | Create, invite/add, and inspect basic membership |

## 9. Scaling and Allocation Rules

### Headcount scaling

```text
required = baseQuantity * selectedPeople / baseServings
```

- Use decimal arithmetic.
- Round mass or volume upward once to 0.001.
- Reject zero, negative, and fractional headcounts.
- Block piece quantities that do not result in a whole piece.

### Batch availability

- Usable quantity includes positive balance batches that expire today or later.
- Exclude batches with expiry before the supplied business date.
- Sort dated batches by expiry date, then batch ID.
- Place undated batches after dated batches.
- Shortage is `max(required - usable, 0)`.

### Cooking allocation

- Recalculate requirements during confirmation.
- Lock and re-read stock.
- Deduct earliest eligible batches until requirement is met.
- Commit all changes atomically.

## 10. Test Strategy

## Unit tests

- Headcount validation.
- Scaling and upward rounding.
- Fractional-piece detection.
- Shortage calculation.
- Earliest-expiry batch ordering.
- Nutrition per-serving calculations.
- Effective-dated goal selection.
- Snapshot diary correction and removal.

## Spring integration tests

- Ingredient and batch creation.
- Flyway migration.
- Recipe and recipe-line persistence.
- Availability preview without mutation.
- Cooking transaction rollback.
- Concurrent cooking.
- Retry key fingerprint behavior.
- Household authorization.
- Recipe revision locking.

## PostgreSQL tests

Run all stock and concurrency tests against PostgreSQL. H2 may test service behavior but must not be the authority for transaction or locking validation.

## API tests

Maintain an HTTP collection or API test suite covering the 20 acceptance scenarios.

## Frontend tests

- Form validation.
- Headcount updates.
- Shortage and block states.
- Macro display at base/one/selected scale.
- Intake create/edit/remove flows.
- Effective goal rendering.
- Household access-state handling.

## 11. Acceptance Matrix

| UC range | Phase | Required verification |
|---|---|---|
| UC01-UC04 | Phase 2 | Ingredients, batches, expiry, and validation |
| UC05-UC10 | Phase 3-4 | Recipe scaling, shortages, and cooking deduction |
| UC11-UC15 | Phase 5 | Macro entry, logging, scaling, and snapshots |
| UC16-UC20 | Phase 5 | Effective goals and diary correction |
| FR1-FR12 | Phase 2-5 | Feature requirement coverage |
| NFR1-NFR8 | Phase 7 | Integrity, security, privacy, precision, concurrency, and operations |

## 12. Future Increment Plan

## Increment A: Pantry history and unit conversion

- Purchase and receipt history.
- Stock movement correction and discard.
- Opening balances.
- Kilogram/litre input conversion.
- Reject incompatible or unrepresentable amounts.

## Increment B: Weekly planning

- Scheduled meal slots.
- Per-day projected allocation.
- Stable order for duplicate slots and tie dates.
- Scheduling without stock consumption.
- Link cooking session to planned meal.

## Increment C: Shopping lists and suggestions

- Aggregate meal shortages.
- Preserve manual quantity edits.
- Receive purchased quantity as new batch.
- Suggest cookable meals based on soon-expiring groceries.
- Waste and report summaries.

## Increment D: Household growth

- Owner invitations and joining.
- Member removal.
- Advanced roles.
- Shared timezone and expiry reminders.
- Cross-member stock activity history.

## Increment E: Barcode and optional AI

- Barcode provider lookup.
- Manual fallback.
- AI meal generation.
- Mandatory same inventory preview before suggestion confirmation.

## 13. Proposed Milestone Sequence

| Milestone | Main outcome |
|---|---|
| M0 | Running foundation and database migration |
| M1 | Household, ingredient, and batch workflows |
| M2 | Recipe and availability preview |
| M3 | Atomic cooking confirmation |
| M4 | Nutrition and daily diary |
| M5 | React workflow integration |
| M6 | PostgreSQL hardening and release acceptance |

## 14. Decisions Still to Confirm During Implementation

| Area | Recommendation until confirmed | Why it matters |
|---|---|---|
| Authentication | Start with local Spring Security credentials or a simple development login | Required for basic household membership and profile ownership |
| Household provisioning | Create one household and owner automatically for a local user | Keeps the MVP usable before invitations are complete |
| Invitations | Use server-generated invite codes or links in the first increment | Avoids treating household support as a separate external account system |
| React package setup | Create a Vite React/TypeScript application in a `frontend` folder | Provides a clear independent build and API proxy |
| UI component library | Use a lightweight React library unless the team has an existing preference | Establishes forms and tables without changing the backend design |
| Docker | Add Compose only after H2 and PostgreSQL profiles are stable | The runtime target is PostgreSQL, but local setup speed should remain good |

These items do not block the first inventory implementation because the domain and API boundaries can be designed without finalizing the external authentication provider.

## 15. Definition of Done

A feature is complete only when:

- Its acceptance scenarios pass.
- Validation is enforced at the API and service boundaries.
- Household ownership is enforced.
- Flyway migration is included when schema changes are required.
- Unit and integration tests cover the business behavior.
- The React flow updates from backend responses.
- Errors are structured and actionable.
- Concurrency or retry behavior is tested where stock is changed.
- Existing pantry, recipe, and diary history remains valid.
- The feature is documented in the API collection and user-facing UI.

## 16. Recommended Start

The first implementation task should be Phase 0 plus the smallest household and inventory slice:

1. Configure PostgreSQL test and H2 local profiles.
2. Add Flyway and baseline migration.
3. Implement household/profile entities and membership authorization.
4. Implement ingredient entities and registration.
5. Implement stock batch receipt and usable-stock list.
6. Add one React inventory flow.
7. Add UC01-UC04 tests before proceeding to recipes.

This is the safest foundation because recipe scaling and cooking depend on correct inventory ownership, units, and batch dates.
