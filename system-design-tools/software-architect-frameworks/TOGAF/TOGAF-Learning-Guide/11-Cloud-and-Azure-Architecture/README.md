# 11. TOGAF with Cloud and Azure

[Back to the guide](../README.md) | [Roadmap, Level 5](../00-Learning-Roadmap/README.md)

TOGAF does not depend on a cloud provider. These notes use Azure as the example and show where each cloud decision belongs in the ADM.

1. [Adoption strategy and landing zones](01-adoption-and-landing-zones.md): strategy, management groups, subscriptions, networking and identity.
2. [Application, integration and data services](02-application-and-data-services.md): AKS, App Service, API Management, messaging, databases and monitoring.
3. [Resilience, security and hybrid cloud](03-resilience-security-hybrid.md): availability, disaster recovery, compliance and connection to on-premises systems.
4. [Moving a Java application to Azure with the ADM](04-java-migration-with-adm.md): migration strategies, phase by phase.

## Three frameworks, three jobs

| Framework | Answers | Owner |
|---|---|---|
| **TOGAF ADM** | What change does the enterprise need, and how do we govern it? | The Open Group |
| **Cloud Adoption Framework (CAF)** | How does an organization adopt Azure? | Microsoft |
| **Azure Well-Architected Framework (WAF)** | Is this workload well designed? | Microsoft |

They work together. Use the ADM for the enterprise decision, CAF for the cloud foundation, and WAF to review one workload. The mapping in these notes is practical interpretation **[Practice]**.

> Azure names, limits and prices change often. The notes teach how to choose. Check the current product page before you commit **[Verify]**.
