# Roadmap

One PR per item, in this order. Amounts here are made up.

Only items marked **Agreed** are ready to build. For the others, the direction is set but the details need Yushir's yes first.

## Plan

### 1. Keep history (**Agreed**)

Today, starting a new budget deletes every transaction.

- Each budget gets its own record: start date, planned end date, actual end date, starting amount and currency.
- Every transaction belongs to a budget.
- Starting a new budget closes the old one. Nothing is deleted.
- A "Past budgets" list opens an old budget with the same charts and spends, read-only.
- Remove the destructive migration fallback, so a missing migration fails loudly instead of wiping data.
- Existing data upgrades into the first budget record.
- The daily amount calculation does not change.

### 2. Top-ups you can see

Editing the budget amount overwrites the original. A R5 000 budget raised to R6 000 should show R5 000 plus a R1 000 top-up, with its date.

### 3. Refunds and mid-month money

A refund reduces what was spent. It is not income. New money is a separate entry. How each one changes today's amount still needs deciding.

### 4. Month view

See the whole period at a glance, not only today.

### 5. Import bank statements from CSV

For checking against the bank after the fact. Importing the same file twice must not create duplicates.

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
