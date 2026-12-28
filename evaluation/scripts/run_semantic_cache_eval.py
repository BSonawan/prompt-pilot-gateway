#!/usr/bin/env python3
"""
Runs the 50-pair Semantic Cache Threshold Evaluation using the compiled Java gateway classes.
"""
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DATASET = sys.argv[1] if len(sys.argv) > 1 else "evaluation/data/semantic_cache_50_pairs.json"
REPORT = sys.argv[2] if len(sys.argv) > 2 else "evaluation/reports/semantic-cache-evaluation-report.md"


def main():
    cp_file = ROOT / "target" / "cp.txt"
    if not cp_file.exists() or not (ROOT / "target" / "classes").exists():
        mvnw = "mvnw.cmd" if sys.platform.startswith("win") else "./mvnw"
        subprocess.run(
            [str(ROOT / mvnw), "-B", "-q", "test-compile", "dependency:build-classpath", "-Dmdep.outputFile=target/cp.txt"],
            cwd=ROOT,
            check=True,
        )

    sep = ";" if sys.platform.startswith("win") else ":"
    cp = f"target/classes{sep}" + cp_file.read_text(encoding="utf-8").strip()
    subprocess.run(
        ["java", "-cp", cp, "com.smartllmgateway.evaluation.SemanticCacheEvalCli", DATASET, REPORT],
        cwd=ROOT,
        check=True,
    )


if __name__ == "__main__":
    main()
