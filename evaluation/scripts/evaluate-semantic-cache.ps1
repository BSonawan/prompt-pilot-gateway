param(
    [string]$Dataset = "evaluation/data/semantic_cache_50_pairs.json",
    [string]$Report = "evaluation/reports/semantic-cache-evaluation-report.md"
)

$ErrorActionPreference = "Stop"
$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$projectRoot = Resolve-Path (Join-Path $scriptDir "..\..")
Set-Location $projectRoot

Write-Host "Running 50-Pair Semantic Cache Threshold Evaluation..."
.\mvnw.cmd -B -q test-compile dependency:build-classpath "-Dmdep.outputFile=target/cp.txt"
$cp = "target/classes;" + (Get-Content target/cp.txt -Raw).Trim()
java -cp $cp com.smartllmgateway.evaluation.SemanticCacheEvalCli $Dataset $Report
