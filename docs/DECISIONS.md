# Project decisions

The proposal and implementation plan define the requirements. The user's attached implementation instructions and subsequent approvals take precedence where they differ. Decisions recorded here reflect the review and the user's approval on 18 December 2026.

## Confirmed decisions

| Area | Decision |
| --- | --- |
| Delivery scope | Build FoodBuddy as a shared-household pantry, recipe, cooking and personal nutrition application. Start with local operation. |
| Delivery workflow | Deliver one approved vertical slice at a time. Include migration, backend, validation, authorization, tests and React UI as applicable. Run the full test suite and report the results before proceeding. |
| Database | Use file-based H2 in PostgreSQL compatibility mode. Keep Flyway migrations and persistence portable, with PostgreSQL adoption through configuration. Use `NUMERIC(16,3)` for quantities. |
| Database verification | Run the full suite, including concurrency, retry and rollback tests, against H2 initially. Defer PostgreSQL integration and final locking verification until PostgreSQL is adopted. |
| Authentication | Email and password with Spring Security cookie-based sessions. Defer email verification and password reset. |
| Household membership | A person without a household may create one or join an existing household by its random, unguessable join ID. Each person belongs to at most one household. The join ID is separate from the database key. Owners can regenerate the join ID and remove members. Members can leave. |
| Roles | Owners and members can manage shared recipes and stock. Household administration is owner-only. |
| Timezone | Default to the creator's browser timezone and allow the household owner to change it. Evaluate stock expiry using the household's local date. |
| Stock movements | Record receipts, corrections, discards and cooking deductions as movements. Require a reason for stock corrections and discards. Reconcile each batch's balance to its movements. |
| Batch dates | Allow receipt and expiry date edits, recording the actor and reason. |
| Allocation | Use earliest expiry, then batch ID. Undated batches come last. |
| History | Archive used ingredients, recipes and batches. Preserve referenced history. |
| Cooking | Preview without changing stock. Confirm atomically, recalculate with current balances, lock ingredients consistently, check recipe revision and handle request retries. |
| Diary snapshot | Store recipe ID, dish name, original base servings, portion quantity and per-serving macro values. Historical entries retain their snapshot when a recipe changes. |
| Incomplete nutrition | An incomplete macro profile blocks portion logging. An explicit zero is valid. This corrects the conflicting wording in the plan. |
| Recipe serving changes | When base servings change, require completion or reconfirmation of the macro profile. |
| Barcode | Provide a Scan navigation item and a page saying barcode scanning is coming soon. |
| Backend package | Normalize `com.example.FoodBuddy` to `com.example.foodbuddy` during foundation setup. |
| UI | React and TypeScript, minimal styling, one accent colour and typeface, 8 px spacing, responsive from 360 px, keyboard access and WCAG AA contrast. Approve design tokens, Pantry and Cooking sketches, and UI libraries before building screens. |
| Git | Create a branch per approved slice, use small Conventional Commits with their tests, and report the branch log. Push, merge and history rewrites require user approval. |
| Slice 1 verification | The user approved starting foundation code while deferring JDK setup, then provided OpenJDK 27.0.1.1 for verification. Keep the Maven compilation target at Java 21. The full Maven build and local file-database restart checks passed with the supplied JDK. |

## Open decisions

| Area | Resolve before |
| --- | --- |
| Deployment target beyond local operation and submission deadline | Release planning, or earlier if it affects a slice |
| Household owner departure policy | Slice 3 |
| Frontend libraries and design approval | Slice 2 |

Additional ambiguities and conflicting requirements must be raised before implementation depends on them.

## Acceptance mapping

| Slice | Goal | Functional requirements | Use cases |
| --- | --- | --- | --- |
| 1 | Backend foundation | Infrastructure | Fresh migration and build |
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
