# Continuous Architecture and DevOps

Previous: [Agile Enterprise Architecture](01-agile-enterprise-architecture.md) | [Module index](README.md) | Next: [Enough documentation](03-enough-documentation.md)

## 1. Topic overview

**Continuous architecture** treats architecture as something maintained with every change. This note covers its tools: **CI/CD governance**, **Infrastructure as Code**, **fitness functions** and alignment with **DevOps**.

## 2. Why it matters

A team that releases daily cannot wait for a monthly review. If the only control is a meeting, either delivery slows or the control is skipped. Moving checks into the pipeline gives faster feedback *and* stronger evidence.

## 3. Key concepts

- **Fitness function:** an objective check of an architecture characteristic.
- **Infrastructure as Code:** environments described in versioned files.
- **Drift:** difference between the description and reality.
- **Policy as code:** rules that a machine can evaluate.
- **Error budget:** the amount of failure that a service level objective allows.

## 4. TOGAF terminology

| DevOps idea | Closest TOGAF idea | Label |
|---|---|---|
| Fitness function | Automated part of an Architecture Compliance review | [Practice] |
| Pipeline evidence | Input to Implementation Governance, Phase G | [Practice] |
| Production measurement | Input to Architecture Change Management, Phase H | [Practice] |
| Policy as code | A way to enforce the Standards Library | [Practice] |

Fitness function comes from *Building Evolutionary Architectures* by Ford, Parsons, Kua and Sadalage. It is not a TOGAF term.

## 5. Detailed explanation

### From review to pipeline

| Stage | Check | If it fails |
|---|---|---|
| Developer's computer | Unit tests, module rules | Fix now |
| Pull request | Boundaries, API compatibility, secrets, dependencies | Block the merge |
| Build | Tests, image scan, component list (SBOM), signature | Block |
| Environment change | Policy on infrastructure plan | Block |
| Release | Health, gradual rollout | Stop or go back |
| Production | Service levels, drift, cost | Alert, review |

### Which checks need people?

| Machine | People |
|---|---|
| Is the rule followed? | Is it the right rule? |
| Is the API compatible? | Does the API express the right concept? |
| Is latency below the limit? | Is the limit what customers need? |
| Is a dependency vulnerable? | Do we accept the risk for ten days? |

### Kinds of fitness function

| Characteristic | Example check | Runs |
|---|---|---|
| Modularity | No cycles between modules | Each build |
| Data ownership | No access to another domain's schema | Each build, and daily in production |
| Performance | 95% within 1 second at 200 requests per second | Nightly |
| Resilience | Claim accepted while Policy is stopped | Weekly |
| Security | No critical vulnerability older than seven days | Daily |
| Cost | Cost per 1,000 claims within range | Weekly |
| Supportability | No runtime within six months of its end of support | Weekly |

A good fitness function has a *reason*, a *limit*, an *owner* and an *action*. A dashboard nobody acts on is decoration.

### Infrastructure as Code

- Review it like application code.
- Keep state files protected, because they may contain secrets.
- Use the same modules in all environments, with different values.
- Allow emergency manual changes, but detect them and return them to code.
- Test destruction and rebuilding of a non-production environment.

### Measuring delivery

DORA's well-known measures include deployment frequency, lead time for changes, change failure rate and recovery time after a failed deployment. Use them to improve a system of work. If you use them to rank teams, people will improve the numbers instead.

## 6. Architecture diagrams

```mermaid
flowchart LR
    C["Change"] --> PR["Pull request:<br/>boundaries, contracts,<br/>secrets"]
    PR --> BU["Build:<br/>tests, scan,<br/>signature"]
    BU --> PO["Infrastructure plan:<br/>policy check"]
    PO --> RO["Gradual release:<br/>5%, 25%, 100%"]
    RO --> PD["Production:<br/>service levels, drift"]
    PD -->|"measures"| AR["Architecture<br/>decisions"]
    AR -->|"new or changed checks"| PR
    EX["Exception with<br/>end date"] -.-> PR
```

## 7. Real-world enterprise example

### Meridian's first seven checks

| Check | Principle or requirement | Result in the first month |
|---|---|---|
| Module cycles | *Changes Can Be Released Independently* | 14 found in three services |
| Cross-domain database access | *One Source for Each Fact* | 1, already known (EXC-007) |
| API compatibility | Same | Stopped two breaking changes |
| Secrets in code | Security | 3 found, replaced and cancelled |
| Critical vulnerabilities | Security | 22, then a plan by age |
| Claim accepted without Policy | REQ-023 | Failed twice, then passed |
| Runtime support dates | G3 | 2 services close to the limit |

**Introducing them.** Each check began by reporting only. Existing problems were recorded as a baseline, so that only *new* ones failed a build. Teams then reduced the baseline over a quarter. If all 14 cycles had blocked releases on the first day, the checks would have been switched off.

### The effect on the Architecture Board

| | Before | After |
|---|---|---|
| Release reviews per month | 18 | 3 |
| Time from finished to released | 9 days | 1 day |
| Board time spent on compliance | 70% | 20% |

The board now spends its time on direction and exceptions.

## 8. Java/Spring Boot implementation perspective

Structure, checked in the build with ArchUnit:

```java
@AnalyzeClasses(packages = "com.meridian.claims", importOptions = DoNotIncludeTests.class)
class ClaimsFitnessTest {

    @ArchTest
    static final ArchRule modules_have_no_cycles =
        slices().matching("com.meridian.claims.(*)..").should().beFreeOfCycles();
}
```

Supportability, checked weekly against a list of known dates:

```java
record Runtime(String service, String name, LocalDate supportEnds) {}

final class SupportCheck {

    /** Services whose runtime loses support within the given number of months. */
    static List<String> atRisk(List<Runtime> runtimes, LocalDate today, int months) {
        LocalDate limit = today.plusMonths(months);
        return runtimes.stream()
                .filter(r -> !r.supportEnds().isAfter(limit))
                .sorted(Comparator.comparing(Runtime::supportEnds))
                .map(r -> r.service() + ": " + r.name() + " until " + r.supportEnds())
                .toList();
    }
}
```

This small check supports goal G3 better than a yearly audit, because it speaks *before* the problem exists.

| Need | Tool |
|---|---|
| Structure | ArchUnit, Spring Modulith |
| Contracts | Pact, Spring Cloud Contract, OpenAPI comparison |
| Component list | CycloneDX plugin |
| Load | Gatling, k6, JMeter |
| Failure | Testcontainers with Toxiproxy |

## 9. Azure/cloud implementation perspective

A pipeline outline for GitHub Actions. It signs in to Azure without a stored secret:

```yaml
name: claims-service
on:
  pull_request:
  push:
    branches: [main]

permissions:
  contents: read
  id-token: write

jobs:
  verify:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with: { distribution: temurin, java-version: '21', cache: maven }
      - name: Tests, architecture rules and contracts
        run: ./mvnw -B verify

  deploy:
    if: github.ref == 'refs/heads/main'
    needs: verify
    runs-on: ubuntu-latest
    environment: production
    steps:
      - uses: actions/checkout@v4
      - uses: azure/login@v2
        with:
          client-id: ${{ vars.AZURE_CLIENT_ID }}
          tenant-id: ${{ vars.AZURE_TENANT_ID }}
          subscription-id: ${{ vars.AZURE_SUBSCRIPTION_ID }}
      - name: Deploy to 5% of users
        run: ./deploy.sh --traffic 5
```

`deploy.sh` stands for your own deployment step. Pin actions to a commit identifier for stronger supply chain protection, and check for newer major versions.

| Governance need | Azure or GitHub option |
|---|---|
| Rules on resources | Azure Policy |
| Approval for production | Protected environments |
| Drift | Scheduled `terraform plan`, Azure Resource Graph |
| Evidence | Pipeline records, signed images |

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| Block or warn | Protection against flow |
| Central or team pipelines | Consistency against freedom |
| Many or few checks | Coverage against time and noise |
| Rebuild or repair environments | Certainty against speed |

Keep the main pipeline short, about ten minutes if possible. Run slow checks beside it, or at night.

## 11. Common mistakes

- Turning on every check in blocking mode at once.
- Automating a rule that nobody can explain.
- Leaving flaky checks in place. People learn to ignore red.
- Allowing pipeline administrators to change controls without review.
- Using delivery measures to compare people.
- Treating the pipeline as proof that the design is good.

## 12. Best practices

- Start with three checks linked to real risks.
- Record a baseline, and block only new problems.
- Put the reason and the way to fix it in the failure message.
- Review checks each quarter, and remove those without value.
- Protect the pipeline as a production system. It can change everything.

## 13. Interview questions

1. **What is a fitness function? Give an example.**
   An objective, repeatable check of a characteristic we care about, such as "a claim is accepted while Policy is stopped". It shows whether the architecture still has that quality.
2. **How do you govern teams that deploy ten times a day?**
   Agree the limits early, automate the checks, record exceptions, and use human review for decisions that are new, shared or hard to reverse.
3. **How do you handle drift?**
   Detect it on a schedule, find the reason, then return the change to code or remove it. If drift is frequent, the normal route is probably too slow.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which phase provides architectural oversight of the implementation?
   A) Phase E  B) Phase F  C) Phase G  D) Phase H
   **Answer: C.**
2. Monitoring new technology and business change, to decide whether a new architecture cycle is needed, belongs mainly to:
   A) Phase A  B) Phase D  C) Phase G  D) Phase H
   **Answer: D.**
3. **Scenario.** Compliance reviews happen only after development ends, and late findings cause delays. What is the best improvement?
   A) Cancel the reviews
   B) Introduce agreed checkpoints and evidence earlier, including automated checks, and keep formal review for significant matters
   C) Add another review after release
   D) Increase the size of the board
   **Best answer: B.**

## 15. Practical exercise

1. Choose three architecture rules that people check by hand.
2. Automate one, first in reporting mode.
3. Write its reason, limit, owner and action.
4. Record the existing violations as a baseline.
5. Measure your pipeline. Which check takes longest, and has it ever found anything?

**Check:** break the rule on purpose in a branch. Does the check fail, and would the message help a new colleague?

## 16. Summary and key takeaways

- Checks belong as early as possible.
- Machines check rules, and people judge them.
- Begin with a baseline, and block new problems.
- Production measurements should change the architecture.

## 17. Further reading and official references

- [Building Evolutionary Architectures](https://evolutionaryarchitecture.com/)
- [DORA](https://dora.dev/)
- [ArchUnit user guide](https://www.archunit.org/userguide/html/000_Index.html)
- [GitHub Actions: OpenID Connect in Azure](https://docs.github.com/actions/security-for-github-actions/security-hardening-your-deployments/configuring-openid-connect-in-azure)
- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220)
