# Creates (or replaces) and activates the workflow on local n8n, then runs it against sample-pom.xml.
# Usage:  $env:N8N_API_KEY = "<your key>";  ./deploy.ps1

param([string]$BaseUrl = "http://localhost:5678")

$ErrorActionPreference = "Stop"

if (-not $env:N8N_API_KEY) 
{ 
    throw "Set `$env:N8N_API_KEY first (n8n > Settings > n8n API)." 
}

$h = @{ "X-N8N-API-KEY" = $env:N8N_API_KEY; "Content-Type" = "application/json" }
$wfJson = Get-Content "$PSScriptRoot/java-dep-review.workflow.json" -Raw
$name = ($wfJson | ConvertFrom-Json).name

# Replace an older copy so re-running does not register the webhook path twice
$existing = (Invoke-RestMethod "$BaseUrl/api/v1/workflows?limit=250" -Headers $h).data | Where-Object name -eq $name
foreach ($w in $existing) { Invoke-RestMethod "$BaseUrl/api/v1/workflows/$($w.id)" -Method Delete -Headers $h | Out-Null; "Deleted old $($w.id)" }

$wf = Invoke-RestMethod "$BaseUrl/api/v1/workflows" -Method Post -Headers $h -Body $wfJson
Invoke-RestMethod "$BaseUrl/api/v1/workflows/$($wf.id)/activate" -Method Post -Headers $h | Out-Null
"Created + activated workflow $($wf.id): $BaseUrl/workflow/$($wf.id)"

$body = @{ pom = Get-Content "$PSScriptRoot/sample-pom.xml" -Raw } | ConvertTo-Json
$report = Invoke-RestMethod "$BaseUrl/webhook/java-dep-review" -Method Post -ContentType "application/json" -Body $body -TimeoutSec 120
$report.reportMarkdown
"`nVerdict: $($report.verdict)"
