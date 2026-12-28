# Smart LLM Gateway (Java 21 + Spring Boot 3)

A modular, interview-ready **Smart LLM Gateway** built with **Java 21, Spring Boot 3, Maven, PostgreSQL (`pgvector`), Redis, Bucket4j, Resilience4j, JTokkit, and OpenAPI/Swagger**.

## Execution Architecture

Every chat request follows this exact deterministic execution pipeline:

```text
Client Request (POST /api/v1/chat)
  │
  ▼
1. Rate Limiter (Bucket4j)
   ├── Primary: Distributed Token Bucket in Redis (Lettuce)
   └── Fallback: In-memory ConcurrentHashMap<String, Bucket> when Redis is unavailable
  │ (HTTP 429 Too Many Requests if exhausted)
  ▼
2. Smart Cache (Strict Isolation: User + Model + System Prompt + History + Context)
   ├── Tier 1: Exact Cache (Redis SHA-256 fingerprint)
   └── Tier 2: Semantic Cache (Embeddings + PostgreSQL pgvector cosine similarity)
  │ (Cache HIT -> skip Optimizer, Circuit Breaker & LLM Provider)
  ▼
3. Token Optimizer (Independently toggleable techniques + JTokkit verification)
   ├── A. Chat History Optimization (preserves system + important + recent turns)
   ├── B. Document Optimization (section relevance selection; keeps code blocks attached)
   ├── C. Duplicate Text Removal (preserves fenced ```code``` blocks untouched)
   └── D. Response Length Control (maxOutputTokens + optional concise prompt hint)
  │
  ▼
4. Circuit Breaker (Resilience4j: CLOSED <-> OPEN <-> HALF_OPEN)
  │
  ▼
5. LLM Provider (Common LLMProvider interface)
   ├── Primary: OpenAI-Compatible Provider / FakeLLMProvider (testing/local default)
   └── Backup:  Google Gemini Provider / FakeBackupLLMProvider
  │
  ▼
6. Response + PostgreSQL Audit Persistence + Redis Real-Time Counters
```

---

## Technology Stack

- **Language & Framework:** Java 21, Spring Boot 3.3.1, Maven (`mvnw` / `mvnw.cmd`)
- **Web & Validation:** Spring Web, Spring Validation, `RestClient`, Springdoc OpenAPI / Swagger UI
- **Rate Limiting:** Bucket4j 8.14 (`bucket4j_jdk17-core` + `bucket4j_jdk17-lettuce`)
- **Caching & Vector Search:** Redis (Lettuce), PostgreSQL 16 + `pgvector` (with JPA + Java cosine fallback for H2 tests or non-pgvector Postgres)
- **Tokenization:** JTokkit 1.1.0 (`O200K_BASE` for `gpt-4o*` / `o1` / `o3`, `CL100K_BASE` for `gpt-4` / `gpt-3.5` and BPE estimation)
- **Resilience:** Resilience4j (`resilience4j-spring-boot3`)
- **Testing:** JUnit 5, Mockito, MockMvc, `MockRestServiceServer`, H2 (`MODE=PostgreSQL`), Testcontainers (`pgvector/pgvector:pg16`, `redis:7-alpine`)
- **Containerization:** Docker + Docker Compose

---

## Project Structure

```text
smart-llm-gateway/
├── src/main/java/com/smartllmgateway/
│   ├── controller/       # Thin REST controllers (/chat, /stats/*, /circuit-breaker, /health, /optimizer/config)
│   ├── service/          # ChatGatewayService (core pipeline orchestrator)
│   ├── limiter/          # TokenBucketRateLimiterService & RedisBucketBackend
│   ├── cache/            # ExactCacheService, SemanticCacheService, SmartCacheService, Embeddings, Isolation
│   ├── optimizer/        # TokenCountingService, ChatHistory/Document/Duplicate/Length optimizers
│   ├── circuitbreaker/   # LlmCircuitBreakerService (Resilience4j primary->backup failover)
│   ├── provider/         # LLMProvider interface, FakeLLMProvider, OpenAICompatibleLLMProvider, GeminiLLMProvider
│   ├── repository/       # JPA repositories + PgVectorSemanticCacheStore
│   ├── entity/           # RequestAuditLog & SemanticCacheEntry
│   ├── dto/              # Java 21 record DTOs for requests, responses, stats, and errors
│   ├── config/           # GatewayProperties, ModelPricingProperties, RedisConfig, OpenApiConfig, RestClientConfig
│   ├── exception/        # Custom exceptions + GlobalExceptionHandler
│   ├── statistics/       # StatisticsService & PricingCalculator
│   └── evaluation/       # 50-pair Semantic Cache & 50-prompt Optimizer evaluation runners + CLIs
├── src/test/java/        # JUnit 5, Mockito, Concurrency, Isolation, MockMvc, and Testcontainers tests
├── evaluation/
│   ├── data/             # 50-pair semantic cache JSON & 50-prompt optimizer JSON
│   ├── reports/          # Measured markdown evaluation reports
│   └── scripts/          # Python & PowerShell evaluation runners
├── postman/              # Sample Postman collection
├── Dockerfile
├── docker-compose.yml
└── pom.xml
```

---

## Setup & Running Locally

### Prerequisites
- **Java 21** (`java -version`)
- **PostgreSQL 16+** (with `pgvector` extension for vector SQL, or Docker Compose)
- **Redis 7+** (optional locally — gateway automatically falls back to `ConcurrentHashMap` when Redis is down)
- **Docker Desktop** (recommended for full PostgreSQL + `pgvector` + Redis stack)

### 1. Environment Variables
Copy `.env.example` to `.env` and populate secrets **only** via environment variables (never commit `.env` or API keys):

```bash
cp .env.example .env
```

Key variables:
- `SPRING_PROFILES_ACTIVE` (`dev` | `prod` | `test`)
- `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`
- `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD`
- `PRIMARY_LLM_TYPE` (`fake` | `openai`)
- `OPENAI_API_KEY`, `OPENAI_BASE_URL`, `OPENAI_MODEL`
- `BACKUP_LLM_TYPE` (`fake-backup` | `gemini` | `openai`)
- `GEMINI_API_KEY`, `GEMINI_BASE_URL`, `GEMINI_MODEL`

### 2. Run with Docker Compose (PostgreSQL + pgvector + Redis + Gateway)

```bash
docker compose up --build -d
```

Health check:
```bash
curl http://localhost:8080/api/v1/health
```

Swagger UI:
- `http://localhost:8080/swagger-ui.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`

### 3. Run Locally with Maven Wrapper (Zero-Key Dev Mode)

```bash
# Windows PowerShell
.\mvnw.cmd spring-boot:run

# Linux / macOS
./mvnw spring-boot:run
```

---

## REST API Endpoints & Examples

| Method | Endpoint | Purpose |
|---|---|---|
| `POST` | `/api/v1/chat` | Execute full gateway pipeline |
| `GET` | `/api/v1/stats` | Overall request, cache, token, latency, and cost metrics |
| `GET` | `/api/v1/stats/tokens` | Pre-call vs provider token breakdown & per-technique savings |
| `GET` | `/api/v1/stats/cache` | Exact & semantic cache hits, misses, hit rates, threshold |
| `GET` | `/api/v1/stats/redis` | Redis health and in-memory fallback usage count |
| `GET` | `/api/v1/circuit-breaker` | Resilience4j state (`CLOSED`/`OPEN`/`HALF_OPEN`), failure rate, failover counts |
| `GET` | `/api/v1/health` | Dependency health (PostgreSQL, `pgvector`, Redis, Providers) |
| `GET` / `POST` | `/api/v1/optimizer/config` | View or dynamically toggle individual optimizer techniques |

Sample `POST /api/v1/chat` request:

```bash
curl -X POST http://localhost:8080/api/v1/chat \
  -H "Content-Type: application/json" \
  -H "X-API-Key: student-demo-key-1" \
  -d '{
    "model": "gpt-4o-mini",
    "systemPrompt": "You are a concise Java mentor.",
    "prompt": "Explain token bucket rate limiting.",
    "cacheEnabled": true,
    "maxOutputTokens": 256
  }'
```

A full Postman collection with 10 ready-to-import requests is provided at [smart-llm-gateway.postman_collection.json](file:///C:/Users/Ramesh/.gemini/antigravity/scratch/smart-llm-gateway/postman/smart-llm-gateway.postman_collection.json).

---

## Running Tests

```bash
# Run unit, MockMvc integration, and evaluation suite tests
.\mvnw.cmd test
```

### Observed Test Verification Results (Current Environment)
- **Unit, Concurrency, Isolation, MockMvc & Evaluation Tests:** **32 passed, 0 failed** (verified on Windows with Java 21 using H2 `MODE=PostgreSQL`, Mockito, `MockRestServiceServer`, and simulated Redis outages).
- **Testcontainers Integration Test (`DockerPostgresRedisIntegrationTest`):** **1 skipped** (`disabledWithoutDocker = true`) because Docker Desktop daemon was not running in this environment. When Docker is running, this test verifies live `pgvector/pgvector:pg16` cosine SQL (`<=>`), live `redis:7-alpine` Bucket4j distributed rate limiting, exact cache, and semantic cache end-to-end.

---

## Semantic Cache Evaluation Methodology & Measured Results

Dataset: 50 curated question pairs ([semantic_cache_50_pairs.json](file:///C:/Users/Ramesh/.gemini/antigravity/scratch/smart-llm-gateway/evaluation/data/semantic_cache_50_pairs.json)) covering:
- **16 truly equivalent paraphrases**
- **10 reverse-direction pairs** (e.g., *Java to Python* vs *Python to Java*, *Celsius to Fahrenheit* vs *Fahrenheit to Celsius*, *Sort ascending* vs *Sort descending*)
- **8 similar-but-different pairs** (e.g., *Enable auth* vs *Disable auth*, *ArrayList get* vs *ArrayList remove*)
- **8 language & database comparisons** (e.g., *Java vs JavaScript*, *PostgreSQL vs MySQL*, *PostgreSQL vs MongoDB*)
- **8 isolation mismatch pairs** (same question with different system prompts, chat histories, or target models)

Run command:
```bash
python evaluation/scripts/run_semantic_cache_eval.py
```

### Measured Results (`local-hashing-384d` embeddings)

| Threshold | Correct Hits (TP) | False Hits (FP) | Missed Equivalent (FN) | Correct Misses (TN) | Precision | Recall |
|---|---|---|---|---|---|---|
| 0.70 | 9 | 12 | 7 | 22 | 42.86% | 56.25% |
| 0.80 | 7 | 6 | 9 | 28 | 53.85% | 43.75% |
| 0.85 | 5 | 2 | 11 | 32 | 71.43% | 31.25% |
| 0.90 | 3 | 1 | 13 | 33 | 75.00% | 18.75% |
| 0.95 | 1 | 0 | 15 | 34 | 100.00% | 6.25% |

**Key Takeaway:** Lower thresholds (`0.70`–`0.80`) capture more paraphrases but cause dangerous **false cache hits** on reversed/opposite queries (e.g., *Convert Java code to Python* vs *Convert Python code to Java* scored `0.847`, *Enable vs Disable Redis caching* scored `0.769`). Raising the threshold to `0.90`–`0.95` eliminates false hits (`0` false hits at `0.95`), proving why **semantic similarity does not equal identical intent**.

---

## Token Optimizer Evaluation Methodology & Measured Results

Dataset: 50 prompts ([optimizer_50_prompts.json](file:///C:/Users/Ramesh/.gemini/antigravity/scratch/smart-llm-gateway/evaluation/data/optimizer_50_prompts.json)) run identically in **Mode A (Optimizer OFF)** and **Mode B (Optimizer ON)** using JTokkit `O200K_BASE` (`gpt-4o-mini` tokenizer profile).

Run command:
```bash
python evaluation/scripts/run_optimizer_eval.py
```

### Measured Results (50 Prompts)

| Metric | Optimizer OFF (Mode A) | Optimizer ON (Mode B) |
|---|---|---|
| Input tokens (JTokkit measured) | 8,473 | 5,119 |
| Output tokens | NOT RUN (no API key) | NOT RUN (no API key) |
| Total tokens | NOT RUN (no API key) | NOT RUN (no API key) |
| Response latency | NOT RUN (no API key) | NOT RUN (no API key) |
| Input-only estimated API cost (`gpt-4o-mini` @ \$0.15/1M) | \$0.00127095 | \$0.00076785 |
| Required code/keywords preserved | 50 / 50 | 50 / 50 |
| Live model answer quality | NOT RUN (no API key) | NOT RUN (no API key) |

**Per-Technique Input Token Savings Breakdown:**
- **Total input tokens saved:** **3,354 tokens (39.58% reduction)**
- **Chat History Optimization:** 767 tokens saved
- **Document Optimization:** 1,749 tokens saved
- **Duplicate Text Removal:** 838 tokens saved
- **Token increase regressions:** 0 / 50
- **Code/keyword damage cases:** 0 / 50

---

## Honest Scope: Verified vs. Expected vs. Untested

- **Verified by Automated Execution:**
  - All 32 unit, concurrency, cache isolation, optimizer, circuit breaker, `MockRestServiceServer` OpenAI/Gemini schema tests, statistics, and MockMvc REST API tests pass.
  - All 50-pair semantic cache threshold metrics and 50-prompt JTokkit input reduction figures above were directly measured from executing the codebase.
- **Expected Behavior (Configured, Ready to Verify When Services Are Online):**
  - Docker Compose orchestration (`pgvector/pgvector:pg16` + `redis:7-alpine` + Spring Boot container) and `DockerPostgresRedisIntegrationTest` Testcontainers test.
  - Live `OpenAICompatibleLLMProvider` and `GeminiLLMProvider` HTTP execution and real provider usage/latency comparison once `OPENAI_API_KEY` or `GEMINI_API_KEY` are provided.
- **Not Run / Limitations:**
  - Real LLM output tokens, real API latency, and live model answer quality evaluation are explicitly marked **NOT RUN** because no external LLM API keys were present in the environment.
  - The default offline embedding provider (`local-hashing-384d`) uses lexical/n-gram feature hashing; true neural embeddings (`EMBEDDING_PROVIDER_TYPE=openai`) improve semantic paraphrase recall when an API key is configured.

---

## Future Improvements

1. Add an intent/polarity cross-encoder or lightweight classifier before serving semantic cache hits so opposite-direction queries never collide even at `0.80`–`0.85` thresholds.
2. Add streaming Server-Sent Events (`SSE`) support in `LLMProvider` and `ChatController`.
3. Add Prometheus/Grafana metrics export via Micrometer alongside `/api/v1/stats`.
4. Add per-API-key tiered rate limit quotas stored in PostgreSQL/Redis instead of one global capacity setting.
