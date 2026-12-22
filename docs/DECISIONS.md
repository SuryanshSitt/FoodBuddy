# Project decisions

The proposal and implementation plan define the requirements. The user's attached implementation instructions and subsequent approvals take precedence where they differ. Decisions recorded here reflect the review and the user's approval on 18 December 2026.

## Confirmed decisions

| Area | Decision |
| --- | --- |
| Delivery scope | Build FoodBuddy as a shared-household pantry, recipe, cooking and personal nutrition application. Start with local operation. |
| Delivery workflow | Deliver one approved vertical slice at a time. Include backend, validation, authorization, tests and React UI as applicable. Run the full test suite and report the results before proceeding. |
| Database | Use embedded file-based H2 only. Hibernate manages the schema with `ddl-auto=update`; tests use an isolated in-memory H2 database with `create-drop`. No Flyway migrations or PostgreSQL driver are required. Use `NUMERIC(16,3)` for quantities. |
| Database verification | Run the full suite, including concurrency, retry and rollback tests, against H2. PostgreSQL adoption and its database-specific verification are deferred. |
| Authentication | Register with email and password only, then sign in. Use Spring Security cookie-based sessions, CSRF protection, PBKDF2 password hashing, and a 15-character minimum password. Defer email verification and password reset. |
| Household membership | A person without a household may create one or join an existing household by its random, unguessable join ID. Each person belongs to at most one household. The join ID is separate from the database key. Owners can regenerate the join ID and remove members. Members can leave. Owners cannot leave in this release. |
| Roles | Owners and members can manage shared recipes and stock. Household administration is owner-only. |
| Timezone | Default to the creator's browser timezone and allow the household owner to change it. Evaluate stock expiry using the household's local date. |
| Stock movements | Record receipts, corrections, discards and cooking deductions as movements. Require a reason for stock corrections and discards. Reconcile each batch's balance to its movements. |
| Stock corrections and discards | Corrections specify the final balance, with the difference recorded as a signed movement. Allow partial or full discards, and keep depleted batches visible for review and correction. Changes to batch dates are recorded as zero-quantity movements with the previous and updated dates. |
| Batch dates | Allow receipt and expiry date edits, recording the actor and reason. |
| Receipt date validation | Accept any valid calendar dates, including already expired purchases. Expiry determines usable stock, using the household's local date. |
| Allocation | Use earliest expiry, then batch ID. Undated batches come last. |
| History | Archive used ingredients, recipes and batches. Preserve referenced history. |
| Cooking | Preview without changing stock. Confirm atomically, recalculate with current balances, lock ingredients consistently, check recipe revision and handle request retries. |
| Cooking request safety | Acquire the household row lock before request-key lookup and reservation, then lock the recipe and affected ingredients in ascending ID order. Reserve the unique household/request key and write the receipt in the same transaction. Identical retries return the original receipt. Keep pending request keys, servings and revision in browser session storage until the result is known. Widen decimal columns only for aggregate cooking receipt totals so valid stock spread across many batches remains supported. |
| Diary snapshot | Store recipe ID, dish name, original base servings, portion quantity and per-serving macro values. Historical entries retain their snapshot when a recipe changes. |
| Personal intake diary | Keep existing diary entries accessible to their profile owner even after leaving a household. New portions require active household membership and an active recipe with complete, reviewed nutrition. Accept today and past consumption dates in the household timezone, or the browser timezone without a household. Corrections can change portions and consumption date while preserving the original dish and snapshot. Store the original base macro totals and base servings as an exact per-serving snapshot. Sum exact fractions and round only the displayed entry and daily totals. |
| Daily nutrient goals | Keep one optional target set per profile and effective date. Accept today and future effective dates, using the household local date or browser timezone for profiles without a household. Updating an existing effective date replaces only its target set. Blank targets are unset, and each diary date uses the latest goal set effective on or before that date. Calculate progress and remaining or exceeded grams from exact intake totals. Manage personal goals in Settings, linked from the Diary. |
| Incomplete nutrition | An incomplete macro profile blocks portion logging. An explicit zero is valid. This corrects the conflicting wording in the plan. |
| Recipe serving changes | When base servings change, require completion or reconfirmation of the macro profile. |
| Dish macro review | Use the existing recipe revision for nutrition edits to reject stale saves. Keep previous base totals when servings or ingredients change, retain the reviewed serving count where known, and hide per-serving and selected-serving nutrition until the totals are reconfirmed. Mark incomplete profiles until every macro has a value, including explicit zero. |
| Recipe population | Build the local recipe catalog and editor in Slice 7. Add Gemini-assisted recipe drafts in a separately approved follow-up before Slice 8. Users review and save generated ingredient quantities, servings and instructions locally. The Gemini integration is deferred until Slice 7 is complete. |
| Gemini recipe drafts | Use the Interactions API for recipe generation only, with a backend environment key and structured response validation. Save missing household ingredients only when a reviewed draft is saved. Include editable estimated base-recipe protein, carbohydrate and fat totals in grams, stored locally for Slice 10. Changes to base servings or ingredient quantities require macro reconfirmation. |
| Barcode | Provide a Scan navigation item and a page saying barcode scanning is coming soon. |
| Backend package | Use `com.example.foodbuddy` with layer-based packages including `models`, `controllers`, `repositories`, `services`, `config`, `filters`, and `exceptions`. |
| UI | React and TypeScript with Vite, React Router, plain CSS, native Fetch, Vitest and React Testing Library. Use system sans-serif, forest green `#25634A`, neutral surfaces and an 8 px spacing scale. Responsive from 360 px with keyboard access and WCAG AA contrast. The Pantry and Cooking sketches and technology choices were approved before Slice 2. |
| Git | Create a branch per approved slice, use small Conventional Commits with their tests, and report the branch log. Push, merge and history rewrites require user approval. |
| Slice 1 verification | The user provided OpenJDK 27.0.1.1 for verification. Keep the Maven compilation target at Java 21. |

## Open decisions

| Area | Resolve before |
| --- | --- |
| Deployment target beyond local operation and submission deadline | Release planning, or earlier if it affects a slice |

Additional ambiguities and conflicting requirements must be raised before implementation depends on them.

## Foundation simplification

Following the initial foundation commit, the user requested H2-only operation without a migration directory and a conventional layered package structure. These decisions supersede the proposal, plan and earlier decisions about Flyway, PostgreSQL compatibility mode and feature-oriented packages.

## Acceptance mapping

| Slice | Goal | Functional requirements | Use cases |
| --- | --- | --- | --- |
| 1 | Backend foundation | Infrastructure | H2 startup, persistence and build |
| 2 | React shell and Scan | Additional approved scope | App startup and Scan page |
| 3 | Authentication and household | Additional approved scope | Household boundaries |
| 4 | Ingredients | FR1 | UC01 |
| 5 | Stock receipts and pantry | FR2 | UC02–UC04 |
| 6 | Corrections and stock history | Additional approved scope | Movement reconciliation |
| 7 | Recipes | FR3 | UC05 |
| 8 | Scaling and availability | FR4–FR6 | UC06–UC09 |
| 9 | Transactional cooking | FR7 | UC10 |
| 10 | Dish macros | FR8–FR9 | UC11–UC13 |
| 11 | Intake diary | FR10, FR12 | UC14, UC15, UC18 |
| 12 | Daily goals | FR11–FR12 | UC16, UC17, UC19, UC20 |
| 13 | Release verification | FR1–FR12 | UC01–UC20 |

| Non-functional requirement | Slices |
| --- | --- |
| NFR1 — Integrity and atomicity | 5, 6, 9 |
| NFR2 — Usability and precision | 2, 4–12 |
| NFR3 — Testability and operations | 1, 13 (PostgreSQL verification deferred) |
| NFR4 — Performance | 5, 6, 8, 13 |
| NFR5 — Concurrency | 5, 6, 9 (PostgreSQL verification deferred) |
| NFR6 — Retry and edit safety | 7, 9 |
| NFR7 — Household access control | 3–12 |
| NFR8 — Nutrition integrity and privacy | 10–12 |
