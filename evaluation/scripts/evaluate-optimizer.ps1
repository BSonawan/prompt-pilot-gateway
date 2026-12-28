param(
    [string]$Dataset = "evaluation/data/optimizer_50_prompts.json",
    [string]$Report = "evaluation/reports/optimizer-evaluation-report.md"
)

$ErrorActionPreference = "Stop"
$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$projectRoot = Resolve-Path (Join-Path $scriptDir "..\..")
Set-Location $projectRoot

Write-Host "Running 50-Prompt Token Optimizer Evaluation (Mode A OFF vs Mode B ON)..."
if (-not $env:OPENAI_API_KEY -and -not $env:GEMINI_API_KEY) {
    Write-Warning "No real LLM API key found in OPENAI_API_KEY or GEMINI_API_KEY. Live model comparison will be marked NOT RUN; JTokkit input tokenization measurements will still execute."
}

.\mvnw.cmd -B -q test-compile dependency:build-classpath "-Dmdep.outputFile=target/cp.txt"
$cp = "target/classes;" + (Get-Content target/cp.txt -Raw).Trim()
java -cp $cp com.smartllmgateway.evaluation.RealModelOptimizerEvalCli $Dataset $Report
