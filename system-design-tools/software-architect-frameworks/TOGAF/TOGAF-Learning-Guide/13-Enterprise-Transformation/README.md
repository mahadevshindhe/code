# 13. Enterprise Architecture Strategy and Transformation

[Back to the guide](../README.md) | [Roadmap, Level 6](../00-Learning-Roadmap/README.md)

Earlier modules explained the parts. This one is about using them to change a whole enterprise.

1. [From strategy to roadmap](01-strategy-to-roadmap.md): alignment, current, target and transition states, gaps, roadmap and migration strategy.
2. [Portfolio and legacy decisions](02-portfolio-and-legacy.md): rationalization, build or buy, legacy modernization and technology lifecycle.
3. [Value, cost and risk](03-value-cost-and-risk.md): the business case, cost optimization, value realization and risk.
4. [Modernization scenarios](04-modernization-scenarios.md): five situations to practise on.

## The chain that must not break

```mermaid
flowchart LR
    G["Goal"] --> C["Capability"]
    C --> P["Gap"]
    P --> W["Work package"]
    W --> T["Transition"]
    T --> V["Measured value"]
    V -->|"was it enough?"| G
```

Choose any project in your organization, and try to walk this chain in both directions. Where it breaks, you have found either a missing explanation or a project that should not exist.
