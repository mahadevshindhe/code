# Java Dependency Review (n8n workflow)

An n8n workflow that acts as an architecture gate for Java services. Send it a `pom.xml`; it checks every dependency for known vulnerabilities and newer versions, and returns a verdict plus a report.

## Why

Before approving a service, a Java solution architect has to know whether it pulls in known CVEs (Log4Shell, Jackson deserialization, SnakeYAML RCE, ...) and how far behind it is on upgrades. Checking that by hand for every repo is slow. This workflow automates it and can be called from CI as a pre-merge gate.

## How it works

```
Webhook (POST pom.xml)
  -> Parse pom.xml            extracts groupId:artifactId:version, resolves ${properties}
  -> Maven Central latest     latest stable version (repo1.maven.org maven-metadata.xml)
  -> OSV vulnerability lookup known vulnerabilities for that exact version (OSV.dev)
  -> Build architect report   severity ranking, fix versions, verdict, markdown table
  -> Respond with report      JSON response to the caller
```

Both data sources (Maven Central and [OSV.dev](https://osv.dev)) are free and need no credentials.

### Verdicts

| Verdict | Meaning |
|---|---|
| `BLOCK` | At least one CRITICAL or HIGH vulnerability |
| `INCOMPLETE` | A vulnerability lookup failed, so the result cannot be trusted (never reported as PASS) |
| `REVIEW` | Only MODERATE/LOW vulnerabilities |
| `PASS` | No known vulnerabilities |

## Files

| File | Purpose |
|---|---|
| `java-dep-review.workflow.json` | The n8n workflow |
| `deploy.ps1` | Creates/replaces the workflow through the n8n API, activates it, and runs it on the sample |
| `sample-pom.xml` | Test POM with deliberately old versions (log4j 2.14.1, jackson 2.9.8, snakeyaml 1.33) |

## Prerequisites

- n8n running locally in Docker at `http://localhost:5678` (see `../n8n-local/docker-compose.yml`)
- An n8n API key: n8n UI > **Settings > n8n API > Create an API key**
- PowerShell 7 (`pwsh`)
- Internet access from the n8n container (to reach `search.maven.org` and `api.osv.dev`)

## Run

```powershell
# 1. Start n8n (if not already running)
cd ..\n8n-local
docker compose up -d

# 2. Deploy and test
cd ..\java-dep-review
$env:N8N_API_KEY = "<your api key>"
./deploy.ps1
```

`deploy.ps1` prints the workflow URL, the markdown report for `sample-pom.xml`, and the verdict. Re-running it deletes the previous copy first, so the webhook path is never registered twice.

### Manual import (no API key)

In the n8n UI: **Workflows > Import from File** > choose `java-dep-review.workflow.json`, then toggle the workflow to **Active**.

## Call it from anywhere

Endpoint: `POST http://localhost:5678/webhook/java-dep-review`
Body: `{ "pom": "<contents of pom.xml>" }`

PowerShell:

```powershell
$body = @{ pom = Get-Content .\pom.xml -Raw } | ConvertTo-Json
$r = Invoke-RestMethod http://localhost:5678/webhook/java-dep-review -Method Post -ContentType application/json -Body $body
$r.reportMarkdown
```

bash / CI (requires `jq`):

```bash
jq -Rs '{pom: .}' pom.xml | curl -s -X POST http://localhost:5678/webhook/java-dep-review \
  -H 'Content-Type: application/json' -d @- | jq -r '.verdict'
```

To fail a CI build, exit non-zero when the verdict is `BLOCK` or `INCOMPLETE`.

## Response shape

```json
{
  "verdict": "BLOCK",
  "summary": {
    "dependencies": 4, "vulnerable": 3, "critical": 1, "high": 2,
    "outdated": 4, "lookupFailures": 0,
    "skippedManagedVersions": ["org.springframework.boot:spring-boot-starter-web"]
  },
  "reportMarkdown": "# Java Dependency Review: BLOCK ...",
  "dependencies": [
    {
      "coordinate": "org.apache.logging.log4j:log4j-core",
      "scope": "compile", "current": "2.14.1", "latest": "2.26.1",
      "outdated": true, "upgradeTo": "2.25.4", "worstSeverity": "CRITICAL", "lookupFailed": false,
      "vulns": [{ "id": "GHSA-...", "cve": "CVE-2021-44228", "severity": "CRITICAL", "summary": "...", "fixedIn": "2.15.0" }]
    }
  ],
  "generatedAt": "2026-12-04T..."
}
```

## Limitations

- Versions inherited from a parent POM or BOM (e.g. Spring Boot starters without `<version>`) are listed under `skippedManagedVersions`, not checked. For full coverage, send the effective POM: `mvn help:effective-pom -Doutput=effective-pom.xml`.
- Transitive dependencies are not checked, only those declared in the POM (the effective POM does not add them either; use `mvn dependency:list` for that).
- `upgradeTo` is the smallest version that fixes every listed vulnerability (heuristic). Re-run the review with that version to confirm it is clean.
- `latest` is the highest stable version (alpha/beta/RC/milestone/snapshot are ignored); on lookup failure it shows `unknown`, which does not affect the verdict.
- The webhook has no authentication. Keep n8n on localhost, or add Header Auth on the Webhook node before exposing it.

## Test with Bruno

The `bruno/` folder is a [Bruno](https://www.usebruno.com) collection for the live webhook (the workflow must be active).

| Request | Expects |
|---|---|
| 01 Vulnerable sample pom | 200, `BLOCK`, Log4Shell found, `${jackson.version}` resolved, BOM dep skipped, stable `latest` |
| 02 Patched pom | 200, `PASS`, no vulnerable deps |
| 03 Missing pom field | 500 (input rejected) |
| 04 Only BOM-managed deps | 500 (nothing checkable, so no false PASS) |

- **Bruno app:** Open Collection > select `bruno/` > choose the `local` environment > Run collection.
- **CLI:** `cd bruno; npx @usebruno/cli run --env local`

Request 02 can start failing when new CVEs are published for those versions; bump them to the current fix versions.
