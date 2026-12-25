# Contributing

## Working on a lab

1. Read the lab's `README.md` and `architecture/architecture.md`. They are the specification.
2. Create a branch such as `lab-03-redis-rate-limiting`.
3. Implement in small steps, following the lab's exercises.
4. Tick items in the completion checklist only when a test proves them.
5. Update the implementation status in the lab README and in the root README.

If the implementation needs to differ from the specification, change the specification in the same pull request and explain why.

## Documentation

- Concept documents keep the 13 sections in the same order.
- Every architecture statement gets a Mermaid diagram if structure or sequence matters.
- Separate open-source features from commercial features and link vendor documentation.
- Use relative links and check them before committing.
- State the reasons and trade-offs, not only the recommendation.

## Code

- Java 21, Maven Wrapper, formatting according to `.editorconfig`.
- No versions for libraries managed by the BOMs.
- No new dependency without a reason in the pull request.
- Unit tests for filters, integration tests with Testcontainers, end-to-end tests against Compose.
- No secrets in Git. Use `.env`, which is ignored.

## Commits and pull requests

- Write commit subjects in the imperative: `Add Redis key resolver for client quota`.
- Keep pull requests to one lab or one topic.
- Significant decisions need an ADR in `docs/architecture-decisions/`, with the next free number.

## Definition of done for a lab

- [ ] All checklist items proven by tests
- [ ] `docker compose --profile app up -d --build` starts from a clean checkout
- [ ] Commands work in PowerShell and Bash
- [ ] Failure scenarios executed and results recorded
- [ ] Status updated
