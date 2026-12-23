# Infrastructure as Code

> Status: DONE. Notes only, no runnable code.

## 1. Concept

**Infrastructure as code (IaC)** describes networks, databases and permissions in files that are versioned, reviewed and applied automatically.

```mermaid
flowchart LR
    C["Code<br/>desired"] --> P{"plan<br/>compare"}
    S[("State<br/>last known")] --> P
    R["Reality<br/>cloud API"] --> P
    P --> D["Difference:<br/>+ create ~ change - delete"] --> A["apply"] --> R
    A --> S
```

| Approach | Example | You describe |
|---|---|---|
| **Declarative** | Terraform, OpenTofu, CloudFormation, Bicep | The result |
| **General language** | Pulumi, AWS CDK (also in Java) | The result, with loops and classes |
| **Imperative** | Shell scripts, SDK | The steps |
| **Controller** | Crossplane, cloud operators | The result, corrected continuously |

This page uses Terraform. OpenTofu is the open-source fork with largely the same language.

## 2. Why It Matters for an Architect

- **Reproducibility:** a second environment, or a new region after a disaster, takes hours instead of weeks.
- **Traceability:** who opened this port, when, and why? The answer is in Git.
- **Standards become building blocks.** A module for "our database" carries encryption, backup and tags.
- **Risk is concentrated.** One wrong `apply` can delete a production database.

## 3. A Module with Sensible Defaults

```hcl
terraform {
  required_providers {
    aws = { source = "hashicorp/aws" }
  }
}

variable "service" {
  type = string
}

variable "environment" {
  type = string
  validation {
    condition     = contains(["dev", "staging", "prod"], var.environment)
    error_message = "environment must be dev, staging or prod."
  }
}

locals {
  prod = var.environment == "prod"
}

resource "aws_db_instance" "this" {
  identifier        = "${var.service}-${var.environment}"
  engine            = "postgres"
  engine_version    = "17"
  instance_class    = local.prod ? "db.r7g.large" : "db.t4g.medium"
  allocated_storage = 100

  username                    = "app_admin"
  manage_master_user_password = true # AWS stores and rotates it; it never enters the state

  multi_az                  = local.prod
  storage_encrypted         = true
  backup_retention_period   = local.prod ? 14 : 1
  deletion_protection       = local.prod
  skip_final_snapshot       = !local.prod
  final_snapshot_identifier = local.prod ? "${var.service}-final" : null

  tags = { service = var.service, environment = var.environment }

  lifecycle {
    prevent_destroy = true
  }
}

output "endpoint" {
  value = aws_db_instance.this.endpoint
}
```

A team needs only this:

```hcl
module "orders_db" {
  source      = "git::https://git.example.com/platform/modules.git//service-db?ref=v2.3.0"
  service     = "orders"
  environment = "prod"
}
```

- The interface is **small**: two values, not 60 options passed through.
- The version is fixed. Teams update when they are ready.
- `prevent_destroy` stops a plan that would delete the database. It does not help if somebody removes the whole block, so `deletion_protection` also secures it on the cloud side.

## 4. State: The Delicate Part

The **state** links code with real resources. Without it, Terraform would create everything again.

| Rule | Reason |
|---|---|
| Store it remotely, encrypted and versioned | Several people work on it; recovery is possible |
| Lock it | Two simultaneous runs destroy it |
| Treat it as a **secret** | Many attributes are in it in clear text |
| Never edit it by hand | Use `moved`, `import` and `removed` blocks |
| Split it | Smaller blast radius, faster plans |

```hcl
terraform {
  backend "s3" {
    bucket       = "example-tf-state"
    key          = "orders/prod/terraform.tfstate"
    region       = "eu-central-1"
    encrypt      = true
    use_lockfile = true # locking in S3 itself, Terraform 1.10 and later
  }
}
```

### How to split it

```mermaid
flowchart TB
    N["Network<br/>changes yearly"] --> K["Cluster<br/>changes quarterly"] --> O["Orders service<br/>changes weekly"]
    K --> P["Payments service"]
    N --> D["Shared data"]
```

Split by **rate of change, owner and environment**. An error in the Orders code must not be able to touch the network. Separate production from testing by *account*, not only by name.

## 5. Scenario: Drift

At night, someone opens a port in the web console to repair a fault. The code does not know about it. Three weeks later, an unrelated `apply` closes the port, and the service fails again.

```mermaid
flowchart LR
    M["Manual change"] --> DR["Drift"] --> DE["Nightly plan<br/>detects it"] --> Q{"Was it right?"}
    Q -->|yes| CO["Add to the code"]
    Q -->|no| RE["apply restores<br/>the code"]
```

- Run `terraform plan -detailed-exitcode` nightly: exit code 2 means a difference.
- Give people **read access** only in production, plus a recorded emergency path.
- After an emergency change, updating the code belongs to closing the incident.

## 6. Scenario: Reading a Plan

```
# aws_db_instance.this must be replaced
-/+ resource "aws_db_instance" "this" {
      ~ identifier = "orders-prod" -> "order-prod" # forces replacement
```

A harmless-looking rename means **deleting the production database and creating an empty one**.

| Symbol | Meaning | Caution |
|---|---|---|
| `+` | Create | Low |
| `~` | Change in place | May still cause a restart |
| `-/+` | **Replace** | Data loss, new address |
| `-` | Delete | Always ask |

Have the pipeline block plans with `-` or `-/+` on databases, storage and keys, unless a second person approves. If you only rename a resource **in the code**, tell Terraform:

```hcl
moved {
  from = aws_db_instance.this
  to   = aws_db_instance.primary
}
```

## 7. Testing Infrastructure

| Level | Tool | Finds |
|---|---|---|
| Format, syntax | `terraform fmt -check`, `validate` | Typing errors |
| Rules | tflint, Checkov, OPA | Public buckets, missing encryption |
| Module logic | `terraform test` with mocks | Wrong conditions |
| Reality | Temporary account, then destroy | Permissions, quotas, dependencies |

The following test runs in seconds, without a cloud account. Both cases passed:

```hcl
mock_provider "aws" {} # no account and no cost

run "production_is_protected" {
  command = plan

  variables {
    service     = "orders"
    environment = "prod"
  }

  assert {
    condition     = aws_db_instance.this.multi_az && aws_db_instance.this.deletion_protection
    error_message = "production needs a standby and deletion protection"
  }
}

run "unknown_environment_is_rejected" {
  command = plan

  variables {
    service     = "orders"
    environment = "production"
  }

  expect_failures = [var.environment]
}
```

```mermaid
flowchart LR
    PR["Pull request"] --> CH["fmt, validate,<br/>rules, tests"] --> PL["Plan as<br/>a comment"] --> RV["Review"] --> ME["Merge"] --> AP["apply the<br/>saved plan"]
```

Apply exactly the plan that was reviewed (`plan -out=tfplan`, then `apply tfplan`). Saved plans can contain secrets, so protect them like the state.

## 8. Where Does the Boundary Lie?

| Belongs in IaC | Better elsewhere |
|---|---|
| Networks, clusters, databases, IAM | Application deployments: [GitOps](../ci-cd#7-push-or-gitops) |
| Buckets, queues, topics | Database tables: [Flyway](../../05-databases/schema-migrations-flyway) |
| DNS, certificates | Secret *values*: [secrets manager](../../11-security/secrets-management) |
| Dashboards, alerts | Feature flags |

Applications change ten times a day, networks once a month. If both are in one state, each deployment endangers the network.

## 9. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Terraform vs CDK or Pulumi | Simple language, large market; limited logic | Java or TypeScript with tests; easily too clever |
| Terraform vs cloud's own tool | Several providers; manages its own state | New services at once, no state; one cloud only |
| Large vs small states | Everything visible; slow, risky | Isolated; dependencies between states |
| Modules vs copies | One place to fix; coupling | Independent; drift apart |
| Automatic vs manual apply | No drift; needs trust in tests | Control; changes pile up |

**About "multi-cloud":** Terraform works with all clouds, but the *code* does not become portable. An AWS database remains AWS.

## 10. Anti-patterns

- **ClickOps** with later "documentation" in the code.
- **One state for everything.**
- **State in Git.**
- **`apply` from a laptop.**
- **`-target` as a habit.** It leaves half-finished states.
- **Modules that wrap a single resource** and pass on every option.
- **Unpinned provider versions**, or `.terraform.lock.hcl` not in Git.
- **`count` over a list:** removing the first element changes all indices and recreates resources. Use `for_each`.
- **Copied environments** that differ in 200 places.

## 11. Design Checklist

- [ ] All production infrastructure is described in code
- [ ] State is remote, encrypted, versioned and locked
- [ ] States are split by owner, environment and rate of change
- [ ] Production is in its own account
- [ ] Changes go through pull request, plan and review
- [ ] Deleting or replacing data stores needs special approval
- [ ] Data stores are protected twice against deletion
- [ ] Rules and tests run in the pipeline
- [ ] Drift is detected daily
- [ ] The pipeline uses short-lived credentials
- [ ] Rebuilding an environment from code has been tried
- [ ] Tags for owner and cost centre are mandatory

---

## 12. Interview Questions

1. **Declarative vs imperative?**
   Declarative describes the target, and the tool calculates the steps. Repetition changes nothing if everything is already correct.

2. **What is the state for?**
   It maps code to real resources and makes differences computable. It is sensitive and must be locked.

3. **What is drift, and what do you do about it?**
   Reality deviates from code. Detect it with regular plans, restrict manual rights, and then adopt or revert.

4. **How do you prevent accidental deletion of a database?**
   `prevent_destroy`, deletion protection in the cloud, plan checks in the pipeline, separate state, and tested backups.

5. **How do you structure Terraform for 40 teams?**
   Versioned modules by the platform team, one state per service and environment, rules as code, and a common pipeline.

6. **Terraform or Kubernetes manifests for applications?**
   Terraform for the slow foundation, GitOps for applications, because rate of change and responsibility differ.

7. **How do you bring existing infrastructure under control?**
   Step by step with `import` blocks, until the plan shows no changes. Begin with low-risk resources.

8. **How do you test infrastructure code?**
   Static checks and rules, module tests with mocks, and for critical modules real creation in a temporary account.

---

## 13. References

- Kief Morris, *Infrastructure as Code* (3rd ed., 2025)
- Yevgeniy Brikman, *Terraform: Up & Running* (3rd ed., 2022)
- Terraform documentation: *State*, *Tests*, *Moved blocks* (developer.hashicorp.com)
- OpenTofu documentation (opentofu.org)
- AWS CDK for Java, *Developer Guide*
- Open Policy Agent, *Terraform* (openpolicyagent.org)
