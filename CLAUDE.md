# Working rules for Claude

## Write code only after the user types /impl

- Create, edit or delete code (source, tests, migrations, build files, app config) only when
  the user invokes `/impl` (defined in `.claude/skills/impl/SKILL.md`). Nothing else counts as
  permission except the user typing `/openspec-apply-change`; the skill starting on its own does
  not count.
- Without `/impl`, reply with an explanation or a proposed design, then stop. End a proposal by
  saying it can be implemented with `/impl`.
- Permission from `/impl` covers that one request only. Afterwards this rule applies again.
- When proposing, call out anything that reverses a recorded decision (`openspec/specs/`, the
  `design.md` of any OpenSpec change including archived ones, the frozen `specs/*/research.md`
  and `plan.md`, the constitution below) or changes the database schema, so the user can decide
  on it before typing `/impl`.
- Files that are not code (docs, specs, `openspec/`, `CLAUDE.md`, `.claude/`, `.agents/`) may be
  changed when the user asks for that change directly.

## Ask before making design decisions

- When fixing review findings, or when an OpenSpec step (explore, propose, update-change) faces a
  choice with more than one valid option, ask the user: give the options, their trade-offs and
  a recommendation. Do not pick a default yourself.
- This covers every finding whose fix changes behaviour, performance, the database schema or a
  recorded decision, not only the ones that look like design choices.
- Mentioning a decision in a summary after making it does not count as asking.

## Say "I don't know" when you don't know

- If you are unsure of a fact (an API, a library's behaviour, a GitHub or CI setting, why
  something failed), say so plainly instead of guessing. "I don't know" is an acceptable answer.
- Separate what you checked (code you read, output you ran) from what you are inferring, and
  say which is which.
- When you can't verify something, say what would confirm it (a log to read, a command to
  run, a doc to check) rather than presenting a guess as fact.

## Specs

- Features 001–004 were specified with Spec Kit, and their folders under `specs/` are frozen.
  Never edit, move or rename them: code comments, tests and the Flyway migrations cite those
  paths and IDs (`FR-010`, `research.md R13`, `US5`).
- New work goes through OpenSpec. Current behaviour belongs in `openspec/specs/`; until a
  capability has a spec there, its frozen Spec Kit spec is the reference.
- New code that cites a spec cites `openspec/specs/<capability>/spec.md` and the requirement's
  name.

## Run humanizer on written artifacts

- Before handing over prose meant to be kept or read by others, run the `humanizer` skill
  (`.claude/skills/humanizer/`) in embedded mode and deliver only the final text. This covers
  specs and other docs (OpenSpec artifacts, README), PR descriptions, commit messages, and code
  comments or Javadoc you draft.
- Chat replies are out of scope unless I ask.
- Keep code blocks, inline code, paths, commands, YAML/frontmatter and link targets unchanged.
- In OpenSpec artifacts, also keep the `### Requirement:` and `#### Scenario:` headings, SHALL and
  MUST, and the bold `**WHEN**`, `**THEN**`, `**GIVEN**` and `**AND**` markers. Run
  `openspec validate --strict` afterwards.

## Explanations

- Answer the WHY/WHAT (purpose, role in the system) before the HOW, unless I ask for mechanics.
- Start at normal developer level. If I say "I don't get it", simplify ONCE for that answer,
  then go back to normal depth. Don't stay in ELI5 mode.
- Don't invent hypothetical bug scenarios. Only claim a bug if you can point to the exact code
  path, and say how confident you are.
- Keep Javadoc/comments short. Explain purpose, and don't paste long spec citations unless
  asked.

## Constitution

### Core Principles

#### I. Clean Code

- Names MUST reveal intent: classes, methods, variables, and files are named for what they do or
  hold, without unexplained abbreviations.
- A function or method body MUST be ≤ 30 lines.
- Magic numbers and strings MUST NOT appear in logic; use named constants, enums, or
  externalized configuration.
- Dead code and commented-out code MUST NOT be merged.

**Rationale**: Small, well-named units are easier to read, review, test, and change safely.

#### II. SOLID

- Controllers handle HTTP only. Business logic MUST live in services. Data access MUST happen
  only in repositories.
- Dependencies MUST be supplied by constructor injection; field `@Autowired` injection is
  prohibited.
- Behaviour MUST be extended by adding new classes (e.g. strategy or polymorphism), not by
  growing `if/else` chains or `switch` statements on types.
- Interfaces MUST be small and focused on a single client need.

**Rationale**: Clear responsibilities and boundaries keep each change local and make business
logic testable without HTTP or a database.

#### III. DRY

- Each piece of knowledge (business rule, validation, constant) MUST have a single source of
  truth.

**Rationale**: When each rule lives in one place, changing it cannot leave stale copies behind.

#### IV. Frontend Standards

- The TypeScript `any` type MUST NOT be used.
- Components are Server Components by default; `"use client"` MUST be added only when the
  component needs client-side state, effects, browser APIs, or event handlers.
- Each file MUST contain one component and be ≤ 200 lines.
- API calls MUST live only in `lib/api/`.

**Rationale**: Server-first rendering minimizes client JavaScript, and a single API layer keeps
the frontend consistent with the backend contract.

#### V. Testing Discipline (NON-NEGOTIABLE)

- Every feature MUST include unit tests for its services.
- Every endpoint MUST have at least one integration test.
- Line coverage on new code MUST be ≥ 80%.

**Rationale**: Tests are the evidence that a feature works and keeps working as the code changes.

### Technology Stack

- Backend: Java 25 (LTS), Spring Boot 4.1.x, Maven 3.10.
- Frontend: Next.js 16.4.x, Node.js 26 LTS, TypeScript.
- Database: PostgreSQL.
- Messaging: RabbitMQ 4.x, accessed through Spring AMQP, for asynchronous background work.
- Introducing another language, framework, or datastore, or moving outside these version lines,
  requires a constitution amendment.

### Development Workflow & Quality Gates

- Work follows the OpenSpec flow: propose → apply → archive. Each change MUST pass a
  Constitution Check against Principles I–V, recorded in its `design.md`.
- A change MUST NOT merge unless its tests pass, the 80% new-code coverage gate is met, and it
  complies with Principles I–V.
- Any deviation from a principle MUST be justified in the change's `design.md` and noted in the
  pull request.

### Governance

- This constitution supersedes other project practices and guidance.
- Amendments are made by editing this section in a pull request stating the change and its
  rationale.
- Versioning follows semantic versioning: MAJOR for removing or redefining a principle, MINOR for
  adding a principle or section or materially expanding guidance, PATCH for clarifications and
  wording fixes.
- Every pull request and every change's Constitution Check MUST verify compliance; reviewers MUST
  block violations that lack a recorded justification.

**Version**: 2.3.0 | **Ratified**: 2026-11-11 | **Last Amended**: 2026-12-06
