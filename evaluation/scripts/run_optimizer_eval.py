#!/usr/bin/env python3
"""
Runs the 50-prompt Token Optimizer Evaluation (Mode A: OFF vs Mode B: ON).
Uses real LLM API credentials when OPENAI_API_KEY or GEMINI_API_KEY is exported;
otherwise marks the real-model evaluation as NOT RUN and reports deterministic JTokkit input measurements.
"""
import os
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DATASET = sys.argv[1] if len(sys.argv) > 1 else "evaluation/data/optimizer_50_prompts.json"
REPORT = sys.argv[2] if len(sys.argv) > 2 else "evaluation/reports/optimizer-evaluation-report.md"


def main():
    if not os.environ.get("OPENAI_API_KEY") and not os.environ.get("GEMINI_API_KEY"):
        print("Notice: OPENAI_API_KEY / GEMINI_API_KEY not set. Live real-model section will be marked NOT RUN.")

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
        ["java", "-cp", cp, "com.smartllmgateway.evaluation.RealModelOptimizerEvalCli", DATASET, REPORT],
        cwd=ROOT,
        check=True,
    )


if __name__ == "__main__":
    main()
