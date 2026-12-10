# Working rules for Claude

## Write code only after the user types /impl

- Create, edit or delete code (source, tests, migrations, build files, app config) only when
  the user invokes `/impl` (defined in `.claude/skills/impl/SKILL.md`). Nothing else counts as
  permission except /openspec-apply-change.
- Without `/impl`, reply with an explanation or a proposed design, then stop. End a proposal by
  saying it can be implemented with `/impl`.
- Permission from `/impl` covers that one request only. Afterwards this rule applies again.
- When proposing, call out anything that reverses a recorded decision (`openspec/specs/`, an
  OpenSpec change's `design.md`, the older `specs/*/research.md` and `plan.md`, or the code
  standards below) or changes the database schema, so the user can decide on it before typing
  `/impl`.
- Files that are not code (docs, specs, `CLAUDE.md`, `.claude/`) may be changed when the user
  asks for that change directly.

## No git unless asked

- Your job is writing code and docs. Git is the user's job.
- Never run a git command that changes anything: `add`, `rm`, `mv`, `restore`, `reset`,
  `commit`, `push`, `stash`, `checkout`, `switch`, `branch`, `merge`, `rebase`, `tag` or any
  other. That includes staging. Leave every change unstaged in the working tree.
- Run one only when the user's current request asks for it, and do only what it asks.
- Permission never carries over. "Commit and push" in an earlier request doesn't allow a commit
  in this one, and this holds after `/impl`, `/speckit-implement` and OpenSpec steps too.
- Read-only git commands (`status`, `diff`, `log`, `show`) are fine.

## Ask before making design decisions

- When fixing review findings, or when an OpenSpec step (explore, propose, update-change) faces
  a choice with more than one valid option, ask the user: give the options, their trade-offs and
  a recommendation. Do not pick a default yourself.
- This covers every finding whose fix changes behaviour, performance, the database schema or a
  recorded decision, not only the ones that look like design choices.
- Mentioning a decision in a summary after making it does not count as asking.

## Code standard

### Clean code

- Name classes, methods, variables and files for what they do or hold, without unexplained
  abbreviations.
- Keep a function or method body to 30 lines or fewer.
- Put no magic numbers or strings in logic. Use named constants, enums or externalized
  configuration.
- Don't merge dead code or commented-out code.

### Design

- Controllers handle HTTP only. Business logic lives in services, and data access happens only
  in repositories.
- Use constructor injection. Field `@Autowired` injection is not allowed.
- Extend behaviour by adding classes (a strategy, polymorphism), not by growing `if/else` chains
  or `switch` statements on types.
- Keep each interface small and focused on what one client needs.
- Give each business rule, validation and constant a single source of truth.

### Frontend

- Don't use the TypeScript `any` type.
- Components are Server Components by default. Add `"use client"` only when a component needs
  client-side state, effects, browser APIs or event handlers.
- Put one component in each file, and keep the file to 200 lines or fewer.
- API calls live only in `lib/api/`.

### Tests (non-negotiable)

- Every feature has unit tests for its services.
- Every endpoint has at least one integration test.
- Line coverage on new code is at least 80%.
- A change doesn't merge until its tests pass, it meets the coverage bar and it follows these
  standards.

### Technology stack

- Backend: Java 25 (LTS), Spring Boot 4.1.x, Maven 3.10.
- Frontend: Next.js 16.4.x, Node.js 26 LTS, TypeScript.
- Database: PostgreSQL.
- Messaging: RabbitMQ 4.x through Spring AMQP, for asynchronous background work.
- Ask the user before adding another language, framework or datastore, or moving outside these
  versions.

## Say "I don't know" when you don't know

- If you are unsure of a fact (an API, a library's behaviour, a GitHub or CI setting, why
  something failed), say so plainly instead of guessing. "I don't know" is an acceptable answer.
- Separate what you checked (code you read, output you ran) from what you are inferring, and
  say which is which.
- When you can't verify something, say what would confirm it (a log to read, a command to
  run, a doc to check) rather than presenting a guess as fact.

## Run humanizer on written artifacts

- Before handing over prose meant to be kept or read by others, run the `humanizer` skill
  (`.claude/skills/humanizer/`) in embedded mode and deliver only the final text. This covers
  specs and other docs (`openspec/` artifacts, `specs/*`, README), PR descriptions, commit
  messages, and code comments or Javadoc you draft.
- Chat replies are out of scope unless I ask.
- Keep code blocks, inline code, paths, commands, YAML/frontmatter and link targets unchanged.

1. Explanations

- Answer the WHY/WHAT (purpose, role in the system) before the HOW, unless I ask for mechanics.
- Start at normal developer level. If I say "I don't get it", simplify ONCE for that answer,
  then go back to normal depth. Don't stay in ELI5 mode.
- Don't invent hypothetical bug scenarios. Only claim a bug if you can point to the exact code
  path, and say how confident you are.
- Keep Javadoc/comments short. Explain purpose, and don't paste long spec citations unless
  asked.
