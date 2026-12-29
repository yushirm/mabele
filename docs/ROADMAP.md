# Roadmap

One PR per item, in this order. Amounts here are made up.

Only items marked **Agreed** are ready to build. For the others, the direction is set but the details need Yushir's yes first.

## Plan

### 1. Top-ups you can see

Editing the budget amount overwrites the original. A R5 000 budget raised to R6 000 should show R5 000 plus a R1 000 top-up, with its date.

### 2. Refunds and mid-month money

A refund reduces what was spent. It is not income. New money is a separate entry. How each one changes today's amount still needs deciding.

### 3. Month view

See the whole period at a glance, not only today.

### 4. Import bank statements from CSV

For checking against the bank after the fact. Importing the same file twice must not create duplicates.

## Done

- **Keep history** (0.2.0). Past budgets are kept, read-only. The currency saved with one is whatever was selected when the next budget started.

## Housekeeping

- Bring dependencies up to date, in a PR of its own.
- Work out figures from the transactions instead of keeping running totals. Best looked at with top-ups and refunds.

## Not doing for now

Sync, accounts, a server, and recurring commitments. Revisit after using the app for a full pay cycle.

## Decisions

| Date | Decision | Why |
|---|---|---|
| 2026-12-29 | Fork Buckwheat instead of continuing Budget Calendar | The Android app, keypad and widgets already work well |
| 2026-12-29 | Keep the original package names | Upstream fixes stay easy to merge |
| 2026-12-29 | Icon stays rust red, not wallpaper colours | It has to look different from Buckwheat |
| 2026-12-29 | Tests run on the JVM, not an emulator | Faster, and they run on every PR |
| 2026-12-29 | Only closed budgets get their own record | The current budget keeps working as before, and existing data needs no conversion |
| 2026-12-29 | A missing database migration crashes the app instead of wiping data | Losing history silently is worse |
