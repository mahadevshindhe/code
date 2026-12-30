# 17. Templates and Checklists

[Back to the guide](../README.md)

Copy these, change them, and *delete what you do not need*. An empty section helps nobody.

They are practical layouts **[Practice]**, and not official TOGAF templates. The document *names* come from TOGAF, except for the ADR.

| Template | Use it when | Filled example |
|---|---|---|
| [Architecture Vision and Statement of Work](architecture-vision.md) | You start | [Capstone 1](../15-Capstone-Enterprise-Modernization/01-architecture-vision.md) |
| [Architecture Definition Document](architecture-definition-document.md) | Several domains change | [Capstone 12](../15-Capstone-Enterprise-Modernization/12-architecture-definition-document.md) |
| [Architecture Decision Record](architecture-decision-record.md) | A decision is hard to reverse | [Capstone 13](../15-Capstone-Enterprise-Modernization/13-architecture-decision-records.md) |
| [Gap analysis and roadmap](gap-analysis-and-roadmap.md) | You plan the change | [Capstone 8](../15-Capstone-Enterprise-Modernization/08-gap-analysis.md) |
| [Architecture Contract](architecture-contract.md) | A team starts to build | [Worked set](../05-Architecture-Content-Framework/04-worked-document-set.md#5-architecture-contract) |
| [Compliance assessment and exception](compliance-and-exception.md) | You check, or allow a departure | [Board review](../07-Architecture-Governance/04-worked-board-review.md) |
| [Stakeholders, requirements and risks](registers.md) | All the time | [Requirements](../05-Architecture-Content-Framework/04-worked-document-set.md#2-architecture-requirements-specification) |
| [Phase checklists](phase-checklists.md) | At the end of each ADM phase | |
| [Review checklist](../15-Capstone-Enterprise-Modernization/14-review-checklist.md) | Before a risky step | In the same file |

## Which ones do I need?

| Change | Minimum |
|---|---|
| Small, local, reversible | None. A good pull request |
| Medium, or hard to reverse | ADR |
| One product, several teams | Vision, ADR, contract |
| Several domains or years | All of them, kept short |
