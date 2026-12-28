# Token Optimizer Evaluation Report (50 Prompts)

- Real Model Live API Status: **NOT RUN - No real LLM API credentials configured (OPENAI_API_KEY / GEMINI_API_KEY absent)**
- Tokenizer Model Profile: `gpt-4o-mini` (JTokkit BPE)
- Total Prompts Evaluated: **50**

> **Note:** Real LLM output tokens, API response latency, and live model answer quality are marked `NOT RUN` because no external API credentials were provided. Input token measurements below are 100% genuine JTokkit measurements on the 50 prompts.

| Metric | Optimizer OFF (Mode A) | Optimizer ON (Mode B) |
|---|---|---|
| Input tokens (measured) | 8473 | 5119 |
| Output tokens | NOT RUN | NOT RUN |
| Total tokens | NOT RUN | NOT RUN |
| Avg response time (ms) | NOT RUN | NOT RUN |
| API cost (input-only est. if offline) | $0.00127095 | $0.00076785 |
| Essential code/context preserved | 50/50 | 50/50 |
| Live model answer quality | NOT RUN | NOT RUN |

## Input Token Reduction Breakdown

- Total input tokens saved: **3354** (**39.58%** reduction)
- Chat History Optimization savings: **767** tokens
- Document Optimization savings: **1749** tokens
- Duplicate Text Removal savings: **838** tokens
- Cases where optimization increased tokens: **0**
- Cases where required code/keywords were damaged: **0**
