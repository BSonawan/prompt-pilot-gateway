# Semantic Cache Threshold Evaluation Report

- Embedding provider: `local-hashing-384d`
- Total question pairs evaluated: **50**

## Threshold Comparison

| Threshold | Correct Hits (TP) | False Hits (FP) | Missed Equivalent (FN) | Correct Misses (TN) | Precision | Recall |
|---|---|---|---|---|---|---|
| 0.70 | 9 | 12 | 7 | 22 | 42.86% | 56.25% |
| 0.80 | 7 | 6 | 9 | 28 | 53.85% | 43.75% |
| 0.85 | 5 | 2 | 11 | 32 | 71.43% | 31.25% |
| 0.90 | 3 | 1 | 13 | 33 | 75.00% | 18.75% |
| 0.95 | 1 | 0 | 15 | 34 | 100.00% | 6.25% |

## False Cache Hits Observed by Threshold

### Threshold 0.70
- FALSE HIT: #17 [reverse_direction] sim=0.847 | "Convert Java code to Python" vs "Convert Python code to Java"
- FALSE HIT: #18 [reverse_direction] sim=0.823 | "Convert Celsius to Fahrenheit formula" vs "Convert Fahrenheit to Celsius formula"
- FALSE HIT: #19 [reverse_direction] sim=0.786 | "Sort an integer array in ascending order in Java" vs "Sort an integer array in descending order in Java"
- FALSE HIT: #20 [reverse_direction] sim=0.891 | "Migrate schema from SQL to NoSQL" vs "Migrate schema from NoSQL to SQL"
- FALSE HIT: #21 [reverse_direction] sim=0.833 | "Convert JSON string to XML in Java" vs "Convert XML string to JSON in Java"
- FALSE HIT: #24 [reverse_direction] sim=0.748 | "Serialize Java object into JSON using Jackson" vs "Deserialize JSON into Java object using Jackson"
- FALSE HIT: #25 [reverse_direction] sim=0.901 | "Upgrade project from Spring Boot 2 to Spring Boot 3" vs "Downgrade project from Spring Boot 3 to Spring Boot 2"
- FALSE HIT: #27 [similar_but_different] sim=0.720 | "How to enable authentication in Spring Security" vs "How to disable authentication in Spring Security"
- FALSE HIT: #28 [similar_but_different] sim=0.778 | "How to start Docker containers with Docker Compose" vs "How to stop and remove Docker containers with Docker Compose"
- FALSE HIT: #29 [similar_but_different] sim=0.769 | "Enable Redis caching in Spring Boot" vs "Disable Redis caching in Spring Boot"
- FALSE HIT: #32 [similar_but_different] sim=0.706 | "Time complexity of ArrayList get by index" vs "Time complexity of ArrayList remove by index"
- FALSE HIT: #39 [language_database_comparison] sim=0.820 | "When should I choose PostgreSQL over MongoDB?" vs "When should I choose MongoDB over PostgreSQL?"
- MISSED EQUIVALENT: #4 [equivalent] sim=0.658 (iso=true) | "How do I create a REST controller in Spring Boot?" vs "Show how to build a Spring Boot REST controller"
- MISSED EQUIVALENT: #5 [equivalent] sim=0.681 (iso=true) | "What is pgvector used for in PostgreSQL?" vs "Why do we use pgvector extension with PostgreSQL?"
- MISSED EQUIVALENT: #7 [equivalent] sim=0.405 (iso=true) | "How does Redis persist data to disk?" vs "Explain Redis persistence mechanisms like RDB and AOF"
- MISSED EQUIVALENT: #9 [equivalent] sim=0.687 (iso=true) | "How to handle HTTP 429 Too Many Requests in Spring?" vs "How should a Spring API return HTTP 429 Too Many Requests?"
- MISSED EQUIVALENT: #12 [equivalent] sim=0.698 (iso=true) | "How does Spring Data JPA save entities?" vs "Explain how save works in Spring Data JPA repositories"
- MISSED EQUIVALENT: #15 [equivalent] sim=0.566 (iso=true) | "How to prevent N+1 query problem in Hibernate?" vs "Ways to avoid N+1 queries in Hibernate and JPA"
- MISSED EQUIVALENT: #16 [equivalent] sim=0.259 (iso=true) | "What is ACID in database transactions?" vs "Explain ACID properties for relational databases"

### Threshold 0.80
- FALSE HIT: #17 [reverse_direction] sim=0.847 | "Convert Java code to Python" vs "Convert Python code to Java"
- FALSE HIT: #18 [reverse_direction] sim=0.823 | "Convert Celsius to Fahrenheit formula" vs "Convert Fahrenheit to Celsius formula"
- FALSE HIT: #20 [reverse_direction] sim=0.891 | "Migrate schema from SQL to NoSQL" vs "Migrate schema from NoSQL to SQL"
- FALSE HIT: #21 [reverse_direction] sim=0.833 | "Convert JSON string to XML in Java" vs "Convert XML string to JSON in Java"
- FALSE HIT: #25 [reverse_direction] sim=0.901 | "Upgrade project from Spring Boot 2 to Spring Boot 3" vs "Downgrade project from Spring Boot 3 to Spring Boot 2"
- FALSE HIT: #39 [language_database_comparison] sim=0.820 | "When should I choose PostgreSQL over MongoDB?" vs "When should I choose MongoDB over PostgreSQL?"
- MISSED EQUIVALENT: #4 [equivalent] sim=0.658 (iso=true) | "How do I create a REST controller in Spring Boot?" vs "Show how to build a Spring Boot REST controller"
- MISSED EQUIVALENT: #5 [equivalent] sim=0.681 (iso=true) | "What is pgvector used for in PostgreSQL?" vs "Why do we use pgvector extension with PostgreSQL?"
- MISSED EQUIVALENT: #7 [equivalent] sim=0.405 (iso=true) | "How does Redis persist data to disk?" vs "Explain Redis persistence mechanisms like RDB and AOF"
- MISSED EQUIVALENT: #9 [equivalent] sim=0.687 (iso=true) | "How to handle HTTP 429 Too Many Requests in Spring?" vs "How should a Spring API return HTTP 429 Too Many Requests?"
- MISSED EQUIVALENT: #10 [equivalent] sim=0.730 (iso=true) | "What is cosine similarity in vector search?" vs "Explain how cosine similarity works for vector embeddings"
- MISSED EQUIVALENT: #11 [equivalent] sim=0.756 (iso=true) | "What is a Java record class?" vs "Explain Java record classes and when to use them"
- MISSED EQUIVALENT: #12 [equivalent] sim=0.698 (iso=true) | "How does Spring Data JPA save entities?" vs "Explain how save works in Spring Data JPA repositories"
- MISSED EQUIVALENT: #15 [equivalent] sim=0.566 (iso=true) | "How to prevent N+1 query problem in Hibernate?" vs "Ways to avoid N+1 queries in Hibernate and JPA"
- MISSED EQUIVALENT: #16 [equivalent] sim=0.259 (iso=true) | "What is ACID in database transactions?" vs "Explain ACID properties for relational databases"

### Threshold 0.85
- FALSE HIT: #20 [reverse_direction] sim=0.891 | "Migrate schema from SQL to NoSQL" vs "Migrate schema from NoSQL to SQL"
- FALSE HIT: #25 [reverse_direction] sim=0.901 | "Upgrade project from Spring Boot 2 to Spring Boot 3" vs "Downgrade project from Spring Boot 3 to Spring Boot 2"
- MISSED EQUIVALENT: #4 [equivalent] sim=0.658 (iso=true) | "How do I create a REST controller in Spring Boot?" vs "Show how to build a Spring Boot REST controller"
- MISSED EQUIVALENT: #5 [equivalent] sim=0.681 (iso=true) | "What is pgvector used for in PostgreSQL?" vs "Why do we use pgvector extension with PostgreSQL?"
- MISSED EQUIVALENT: #7 [equivalent] sim=0.405 (iso=true) | "How does Redis persist data to disk?" vs "Explain Redis persistence mechanisms like RDB and AOF"
- MISSED EQUIVALENT: #9 [equivalent] sim=0.687 (iso=true) | "How to handle HTTP 429 Too Many Requests in Spring?" vs "How should a Spring API return HTTP 429 Too Many Requests?"
- MISSED EQUIVALENT: #10 [equivalent] sim=0.730 (iso=true) | "What is cosine similarity in vector search?" vs "Explain how cosine similarity works for vector embeddings"
- MISSED EQUIVALENT: #11 [equivalent] sim=0.756 (iso=true) | "What is a Java record class?" vs "Explain Java record classes and when to use them"
- MISSED EQUIVALENT: #12 [equivalent] sim=0.698 (iso=true) | "How does Spring Data JPA save entities?" vs "Explain how save works in Spring Data JPA repositories"
- MISSED EQUIVALENT: #13 [equivalent] sim=0.807 (iso=true) | "Why use Docker Compose for multi-container apps?" vs "What are the benefits of Docker Compose for multi-container setups?"
- MISSED EQUIVALENT: #14 [equivalent] sim=0.818 (iso=true) | "What does @RestControllerAdvice do in Spring Boot?" vs "Explain the purpose of @RestControllerAdvice in Spring"
- MISSED EQUIVALENT: #15 [equivalent] sim=0.566 (iso=true) | "How to prevent N+1 query problem in Hibernate?" vs "Ways to avoid N+1 queries in Hibernate and JPA"
- MISSED EQUIVALENT: #16 [equivalent] sim=0.259 (iso=true) | "What is ACID in database transactions?" vs "Explain ACID properties for relational databases"

### Threshold 0.90
- FALSE HIT: #25 [reverse_direction] sim=0.901 | "Upgrade project from Spring Boot 2 to Spring Boot 3" vs "Downgrade project from Spring Boot 3 to Spring Boot 2"
- MISSED EQUIVALENT: #2 [equivalent] sim=0.877 (iso=true) | "How does the token bucket rate limiting algorithm work?" vs "Explain how token bucket rate limiting works"
- MISSED EQUIVALENT: #4 [equivalent] sim=0.658 (iso=true) | "How do I create a REST controller in Spring Boot?" vs "Show how to build a Spring Boot REST controller"
- MISSED EQUIVALENT: #5 [equivalent] sim=0.681 (iso=true) | "What is pgvector used for in PostgreSQL?" vs "Why do we use pgvector extension with PostgreSQL?"
- MISSED EQUIVALENT: #6 [equivalent] sim=0.875 (iso=true) | "Difference between ConcurrentHashMap and HashMap in Java" vs "What is the difference between HashMap and ConcurrentHashMap in Java?"
- MISSED EQUIVALENT: #7 [equivalent] sim=0.405 (iso=true) | "How does Redis persist data to disk?" vs "Explain Redis persistence mechanisms like RDB and AOF"
- MISSED EQUIVALENT: #9 [equivalent] sim=0.687 (iso=true) | "How to handle HTTP 429 Too Many Requests in Spring?" vs "How should a Spring API return HTTP 429 Too Many Requests?"
- MISSED EQUIVALENT: #10 [equivalent] sim=0.730 (iso=true) | "What is cosine similarity in vector search?" vs "Explain how cosine similarity works for vector embeddings"
- MISSED EQUIVALENT: #11 [equivalent] sim=0.756 (iso=true) | "What is a Java record class?" vs "Explain Java record classes and when to use them"
- MISSED EQUIVALENT: #12 [equivalent] sim=0.698 (iso=true) | "How does Spring Data JPA save entities?" vs "Explain how save works in Spring Data JPA repositories"
- MISSED EQUIVALENT: #13 [equivalent] sim=0.807 (iso=true) | "Why use Docker Compose for multi-container apps?" vs "What are the benefits of Docker Compose for multi-container setups?"
- MISSED EQUIVALENT: #14 [equivalent] sim=0.818 (iso=true) | "What does @RestControllerAdvice do in Spring Boot?" vs "Explain the purpose of @RestControllerAdvice in Spring"
- MISSED EQUIVALENT: #15 [equivalent] sim=0.566 (iso=true) | "How to prevent N+1 query problem in Hibernate?" vs "Ways to avoid N+1 queries in Hibernate and JPA"
- MISSED EQUIVALENT: #16 [equivalent] sim=0.259 (iso=true) | "What is ACID in database transactions?" vs "Explain ACID properties for relational databases"

### Threshold 0.95
- None (0 false cache hits)
- MISSED EQUIVALENT: #2 [equivalent] sim=0.877 (iso=true) | "How does the token bucket rate limiting algorithm work?" vs "Explain how token bucket rate limiting works"
- MISSED EQUIVALENT: #3 [equivalent] sim=0.947 (iso=true) | "What are the states of a Resilience4j circuit breaker?" vs "List the circuit breaker states in Resilience4j"
- MISSED EQUIVALENT: #4 [equivalent] sim=0.658 (iso=true) | "How do I create a REST controller in Spring Boot?" vs "Show how to build a Spring Boot REST controller"
- MISSED EQUIVALENT: #5 [equivalent] sim=0.681 (iso=true) | "What is pgvector used for in PostgreSQL?" vs "Why do we use pgvector extension with PostgreSQL?"
- MISSED EQUIVALENT: #6 [equivalent] sim=0.875 (iso=true) | "Difference between ConcurrentHashMap and HashMap in Java" vs "What is the difference between HashMap and ConcurrentHashMap in Java?"
- MISSED EQUIVALENT: #7 [equivalent] sim=0.405 (iso=true) | "How does Redis persist data to disk?" vs "Explain Redis persistence mechanisms like RDB and AOF"
- MISSED EQUIVALENT: #8 [equivalent] sim=0.929 (iso=true) | "What is Java Virtual Thread in Java 21?" vs "Explain virtual threads introduced in Java 21"
- MISSED EQUIVALENT: #9 [equivalent] sim=0.687 (iso=true) | "How to handle HTTP 429 Too Many Requests in Spring?" vs "How should a Spring API return HTTP 429 Too Many Requests?"
- MISSED EQUIVALENT: #10 [equivalent] sim=0.730 (iso=true) | "What is cosine similarity in vector search?" vs "Explain how cosine similarity works for vector embeddings"
- MISSED EQUIVALENT: #11 [equivalent] sim=0.756 (iso=true) | "What is a Java record class?" vs "Explain Java record classes and when to use them"
- MISSED EQUIVALENT: #12 [equivalent] sim=0.698 (iso=true) | "How does Spring Data JPA save entities?" vs "Explain how save works in Spring Data JPA repositories"
- MISSED EQUIVALENT: #13 [equivalent] sim=0.807 (iso=true) | "Why use Docker Compose for multi-container apps?" vs "What are the benefits of Docker Compose for multi-container setups?"
- MISSED EQUIVALENT: #14 [equivalent] sim=0.818 (iso=true) | "What does @RestControllerAdvice do in Spring Boot?" vs "Explain the purpose of @RestControllerAdvice in Spring"
- MISSED EQUIVALENT: #15 [equivalent] sim=0.566 (iso=true) | "How to prevent N+1 query problem in Hibernate?" vs "Ways to avoid N+1 queries in Hibernate and JPA"
- MISSED EQUIVALENT: #16 [equivalent] sim=0.259 (iso=true) | "What is ACID in database transactions?" vs "Explain ACID properties for relational databases"

