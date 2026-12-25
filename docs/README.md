# Documentation

| Document | What it answers |
|---|---|
| [`architecture.md`](architecture.md) | How the system is shaped, the quote path as it runs today, what is implemented, and where security/testing/data protection enter |
| [`ROADMAP.md`](ROADMAP.md) | The shop v1 phases in dependency order, each with acceptance criteria written as a command to run and a result to check |
| [`data-protection.md`](data-protection.md) | Per field: why it is held, the lawful basis, the retention period and the deletion path |
| [`feasibility/bambu-studio-cli-headless.md`](feasibility/bambu-studio-cli-headless.md) | Whether headless Bambu Studio slicing works in Docker — reproduction commands, verified findings, and open questions |

## Architecture decision records

<!-- adr-index:start -->
| ADR | Status | What it answers |
|---|---|---|
| [`adr/0001-object-storage.md`](adr/0001-object-storage.md) | superseded by 0003 | The original S3-compatible storage decision and the Phase 0 findings; superseded for v1 by ADR 0003 |
| [`adr/0002-modular-monolith-and-background-worker.md`](adr/0002-modular-monolith-and-background-worker.md) | amended by 0003 | Why one modular monolith instead of microservices; the background worker is deferred by ADR 0003 |
| [`adr/0003-synchronous-quotes-and-local-storage.md`](adr/0003-synchronous-quotes-and-local-storage.md) | accepted | Why quotes are synchronous with in-process guards, order files live on a local volume, and the broker was removed — with the measurements behind it |
| [`adr/0004-multi-item-orders.md`](adr/0004-multi-item-orders.md) | partly-superseded by 0009 | Why an order holds several items placed by model id, and what that changes for pricing, payment and erasure |
| [`adr/0005-passwordless-customer-accounts.md`](adr/0005-passwordless-customer-accounts.md) | partly-superseded by 0011 | Why customer accounts log in by e-mail link instead of a password, how the cookie session and the CSRF guard work, what is retained, and the optional password added on top (addendum) |
| [`adr/0006-quantity-by-arithmetic.md`](adr/0006-quantity-by-arithmetic.md) | partly-superseded by 0007 | Why one copy is sliced and every quantity derived by arithmetic, with the production measurement behind the per-plate overhead and the plate packing |
| [`adr/0007-material-by-factor.md`](adr/0007-material-by-factor.md) | accepted | Why every quote slices the PLA profile and the other filaments scale it by measured time and length factors, with the production measurement behind the factors |
| [`adr/0008-calibration-from-real-orders.md`](adr/0008-calibration-from-real-orders.md) | accepted | Why the pricing constants are checked against a dataset recorded from the slices the quote path already performs, why the full matrix is sliced only when the owner queues a model and starts a pass, and what the report computes |
| [`adr/0009-setup-fee-per-order.md`](adr/0009-setup-fee-per-order.md) | partly-superseded by 0011 | Why the setup fee is charged once per order instead of once per item, and how existing orders were migrated |
| [`adr/0010-account-cart.md`](adr/0010-account-cart.md) | accepted | Why a signed-in customer's cart is stored on the server as a whole-cart replace with copied model files, how another device gets a file back, and how long it is kept |
| [`adr/0011-accounts-required-to-order.md`](adr/0011-accounts-required-to-order.md) | accepted | Why ordering needs an account, what happened to guest checkout, the public order lookup and the guest fee, and how earlier guest orders reach a new account |
<!-- adr-index:end -->

The table above is generated from the front matter of the files in `adr/`; do not edit it by
hand. `./mvnw -q test -Dtest=AdrMetadataTest -Dadr.index.write=true` rewrites it, and the same
test fails the build while it is out of date.

## Conventions

- **ADRs** are numbered, immutable records of a decision and its reasoning. Supersede or add a
  dated addendum rather than rewriting history.
- **ADR front matter** is the one part of an ADR that changes afterwards. Every ADR starts with
  a YAML block: `id`, `title` (the heading's), `status`, `date`, `tags` (feature packages, or
  `architecture` / `storage` for what no package owns), `enforced_by` (test classes that pin
  the decision; `[]` when none does) and `summary` (the table's "What it answers"). A new ADR
  that changes an older one says so with `supersedes` (replaces it as a whole),
  `partly_supersedes` (replaces some of its decisions) or `amends` (defers or adjusts it, the
  decision stands), each a list of ADR numbers, and the older ADR gets the matching
  `superseded_by` / `partly_superseded_by` / `amended_by`. Its `status` follows from those:
  `superseded`, else `partly-superseded`, else `amended`, else `accepted`. The prose
  `**Status:**` line keeps the nuance; the front matter is what `AdrMetadataTest` checks.
- **Feasibility notes** separate *verified* (a command was run, output recorded) from
  *unresolved*. Anything not actually executed is labelled unverified.
- **Component status** in `architecture.md` is tagged `[implemented]`, `[partial]` or
  `[planned]`. A document never implies something works that has not been run.
