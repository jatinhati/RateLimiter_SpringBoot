# RateLimiter — Spring Boot + Bucket4j + Redis

A production-ready **IP-based rate limiter** built with Spring Boot, [Bucket4j](https://github.com/bucket4j/bucket4j), and Redis. Every incoming HTTP request is checked against a per-client-IP token bucket stored in Redis, ensuring that no single client can exceed the configured request threshold within a given time window.

---

## Table of Contents

- [Overview](#overview)
- [How It Works](#how-it-works)
- [Architecture](#architecture)
- [Project Structure](#project-structure)
- [Tech Stack](#tech-stack)
- [Prerequisites](#prerequisites)
- [Getting Started](#getting-started)
  - [1. Clone the Repository](#1-clone-the-repository)
  - [2. Configure Redis](#2-configure-redis)
  - [3. Build the Application](#3-build-the-application)
  - [4. Run the Application](#4-run-the-application)
- [Configuration](#configuration)
- [API Reference](#api-reference)
- [Rate Limiting Behavior](#rate-limiting-behavior)
  - [Successful Request](#successful-request)
  - [Rate Limit Exceeded](#rate-limit-exceeded)
- [Key Components](#key-components)
  - [RateLimitFilter](#ratelimitfilter)
  - [RateLimitingService](#ratelimitingservice)
  - [RateLimitConfig](#ratelimitconfig)
  - [SecurityConfig](#securityconfig)
- [Security](#security)
- [Testing](#testing)
- [Contributing](#contributing)

---

## Overview

Rate limiting is a critical technique for protecting APIs from abuse, preventing denial-of-service attacks, and ensuring fair usage across clients. This project demonstrates a clean, scalable approach using:

- **Token Bucket algorithm** (via Bucket4j) — allows short bursts while enforcing an average request rate.
- **Redis as a distributed state store** — bucket state is shared across all application instances, making it safe for horizontally scaled deployments.
- **Spring Security filter chain** — the rate limiter runs before authentication, ensuring every request is checked regardless of its authentication status.

The default policy allows **10 requests per minute per IP address**.

---

## How It Works

```
Incoming HTTP Request
        │
        ▼
┌─────────────────────┐
│   RateLimitFilter   │  ← Runs before authentication
│  (OncePerRequest)   │
└────────┬────────────┘
         │  Extracts client IP
         │  (X-Forwarded-For or RemoteAddr)
         ▼
┌─────────────────────┐
│ RateLimitingService │  ← Resolves the Bucket for this IP
│  (ProxyManager)     │      from Redis (creates if absent)
└────────┬────────────┘
         │  tryConsumeAndReturnRemaining(1)
         ▼
  ┌──────┴──────┐
  │  Consumed?  │
  └──┬──────┬───┘
    YES      NO
     │        │
     ▼        ▼
  Pass       HTTP 429
  through    Too Many Requests
  (200)      + wait time (seconds)
```

1. The filter extracts the real client IP — checking `X-Forwarded-For` first (for reverse-proxy scenarios), then falling back to `RemoteAddr`.
2. It looks up (or lazily creates) a **token bucket** in Redis keyed by that IP.
3. It attempts to consume one token from the bucket.
4. If a token is available, the request proceeds and the remaining token count is returned in the `X-Rate-Limit-Remaining` response header.
5. If no token is available, the server responds with **HTTP 429** and a JSON body that tells the client how many seconds to wait before retrying.

---

## Architecture

```
┌──────────────────────────────────────────────────────────────┐
│                        Spring Boot App                       │
│                                                              │
│  ┌──────────────┐    ┌───────────────────┐    ┌──────────┐  │
│  │SecurityConfig│───▶│  RateLimitFilter  │───▶│Controller│  │
│  └──────────────┘    └────────┬──────────┘    └──────────┘  │
│                               │                              │
│                     ┌─────────▼──────────┐                  │
│                     │ RateLimitingService │                  │
│                     └─────────┬──────────┘                  │
│                               │                              │
│                     ┌─────────▼──────────┐                  │
│                     │   RateLimitConfig   │                  │
│                     │  (Lettuce / Redis)  │                  │
│                     └─────────┬──────────┘                  │
└───────────────────────────────┼──────────────────────────────┘
                                │
                     ┌──────────▼──────────┐
                     │       Redis          │
                     │  (Bucket State)      │
                     └─────────────────────┘
```

---

## Project Structure

```
RateLimiter_SpringBoot/
├── src/
│   ├── main/
│   │   ├── java/com/ratelimiting/rate_limiting/
│   │   │   ├── RateLimitingApplication.java      # Spring Boot entry point
│   │   │   ├── Config/
│   │   │   │   ├── RateLimitConfig.java           # Redis client & ProxyManager beans
│   │   │   │   └── SecurityConfig.java            # Security filter chain configuration
│   │   │   ├── Controller/
│   │   │   │   └── TestController.java            # Sample public endpoint
│   │   │   ├── filter/
│   │   │   │   └── RateLimitFilter.java           # Core rate-limiting servlet filter
│   │   │   └── Service/
│   │   │       └── RateLimitingService.java       # Bucket resolution logic
│   │   └── resources/
│   │       └── application.properties             # App & Redis configuration
│   └── test/
│       └── java/com/ratelimiting/rate_limiting/
│           └── RateLimitingApplicationTests.java  # Context load test
├── pom.xml                                        # Maven build descriptor
└── README.md
```

---

## Tech Stack

| Technology | Version | Role |
|---|---|---|
| Java | 25 | Language |
| Spring Boot | 4.0.6 | Application framework |
| Spring Web MVC | (BOM) | HTTP layer |
| Spring Security | (BOM) | Security filter chain |
| Bucket4j Core | 8.10.1 | Token bucket algorithm |
| Bucket4j Redis | 8.10.1 | Redis-backed distributed bucket |
| Lettuce | (transitive) | Non-blocking Redis client |
| Spring Data Redis | (BOM) | Redis integration |
| Maven | 3.x | Build tool |
| Redis | 6+ | Distributed state store |

---

## Prerequisites

- **JDK 25** or later
- **Apache Maven 3.6+** (or use the included `./mvnw` wrapper)
- **Redis 6+** running and accessible

---

## Getting Started

### 1. Clone the Repository

```bash
git clone https://github.com/jatinhati/RateLimiter_SpringBoot.git
cd RateLimiter_SpringBoot
```

### 2. Configure Redis

Start a local Redis instance (Docker is the quickest way):

```bash
docker run -d \
  --name redis-ratelimiter \
  -p 6379:6379 \
  redis:7 \
  redis-server --requirepass jatin
```

Or update `src/main/resources/application.properties` to point to your existing Redis instance (see [Configuration](#configuration)).

### 3. Build the Application

```bash
./mvnw clean package -DskipTests
```

### 4. Run the Application

```bash
./mvnw spring-boot:run
```

The application starts on **http://localhost:8080** by default.

---

## Configuration

All configuration is in `src/main/resources/application.properties`:

| Property | Default | Description |
|---|---|---|
| `spring.application.name` | `Rate_Limiting` | Application name |
| `spring.data.redis.host` | `localhost` | Redis server hostname |
| `spring.data.redis.port` | `6379` | Redis server port |
| `spring.data.redis.password` | `jatin` | Redis password (change for production) |

**Rate limit parameters** are set as constants in `RateLimitingService.java`:

| Constant | Value | Description |
|---|---|---|
| `REQUEST_PER_MINUTE` | `10` | Maximum requests per IP per minute |

To change the limit, update the constant and rebuild:

```java
// RateLimitingService.java
private static final int REQUEST_PER_MINUTE = 20; // e.g., allow 20 req/min
```

---

## API Reference

### `GET /api/public/hello`

A publicly accessible test endpoint that demonstrates the rate limiter in action.

**Access:** No authentication required.

**Example request:**

```bash
curl -i http://localhost:8080/api/public/hello
```

---

## Rate Limiting Behavior

### Successful Request

When the client is within their allowed rate, the request proceeds normally and the remaining token count is included in the response header.

**Response headers:**

```
HTTP/1.1 200 OK
X-Rate-Limit-Remaining: 9
```

**Response body:**

```
You are under rate limiting!
```

### Rate Limit Exceeded

When the client has exhausted their tokens, the server rejects the request with **HTTP 429 Too Many Requests**.

**Response headers:**

```
HTTP/1.1 429 Too Many Requests
X-Rate-Limit-Remaining: 42      ← seconds to wait before retrying
Content-Type: application/json
```

**Response body:**

```json
{
  "status": 429,
  "error": "Too many requests. Please try again after 42 seconds."
}
```

The `X-Rate-Limit-Remaining` header on a `429` response contains the number of **seconds** until the bucket refills (not a token count), allowing clients to implement proper back-off logic.

---

## Key Components

### RateLimitFilter

`com.ratelimiting.rate_limiting.filter.RateLimitFilter`

Extends Spring's `OncePerRequestFilter` to guarantee exactly one execution per request. Responsibilities:

- Extracts the real client IP by checking the `X-Forwarded-For` header first (supports reverse-proxy / load-balancer deployments), falling back to `HttpServletRequest.getRemoteAddr()`.
- Delegates to `RateLimitingService` to obtain the bucket for the resolved IP.
- Calls `tryConsumeAndReturnRemaining(1)` — a non-blocking, atomic check-and-consume.
- Passes the request down the filter chain on success, or writes the `429` JSON response on failure.

### RateLimitingService

`com.ratelimiting.rate_limiting.Service.RateLimitingService`

Encapsulates all Bucket4j logic:

- Holds a `ProxyManager<String>` bean (backed by Redis).
- `resolveBucket(String key)` — uses the `ProxyManager` to look up or lazily create a bucket in Redis for the given IP key.
- `getConfig()` — defines the bucket policy: capacity of 10 tokens, refilled completely every 1 minute (`refillIntervally`), which gives a fixed-window-like behaviour within Bucket4j's token-bucket model.

### RateLimitConfig

`com.ratelimiting.rate_limiting.Config.RateLimitConfig`

Spring `@Configuration` that wires up the Redis infrastructure:

- **`RedisClient` bean** — Lettuce client connected to the configured host and port.
- **`ProxyManager<String>` bean** — `LettuceBasedProxyManager` with a `StringCodec` key and `ByteArrayCodec` value codec. Configures an expiration-after-write strategy of **1 hour** so stale IP keys are automatically evicted from Redis.

### SecurityConfig

`com.ratelimiting.rate_limiting.Config.SecurityConfig`

Configures the Spring Security filter chain:

- CSRF is disabled (stateless API).
- Requests to `/api/public/**` are permitted without authentication; all other endpoints require authentication.
- `RateLimitFilter` is inserted **before** `UsernamePasswordAuthenticationFilter`, so rate limiting applies to every request — authenticated or not.

---

## Security

- **Change the Redis password** before deploying to any shared or production environment. The default password (`jatin`) in `application.properties` is for local development only.
- **Do not commit secrets** to source control. Use environment variables or a secrets manager (e.g., HashiCorp Vault, AWS Secrets Manager) for production credentials:

  ```properties
  spring.data.redis.password=${REDIS_PASSWORD}
  ```

- The CSRF protection is disabled because this project is a stateless REST API. If you add session-based endpoints, re-evaluate this setting.

---

## Testing

Run the existing test suite:

```bash
./mvnw test
```

**Manual rate-limit test** — send 11 rapid requests and observe the 429 on the last one:

```bash
for i in $(seq 1 11); do
  echo "Request $i:"
  curl -s -o /dev/null -w "HTTP %{http_code} | X-Rate-Limit-Remaining: %header{X-Rate-Limit-Remaining}\n" \
    http://localhost:8080/api/public/hello
done
```

Expected output: requests 1–10 return `HTTP 200` with a decrementing `X-Rate-Limit-Remaining`, and request 11 returns `HTTP 429`.

---

## Contributing

1. Fork the repository.
2. Create a feature branch: `git checkout -b feature/your-feature`.
3. Commit your changes: `git commit -m "feat: describe your change"`.
4. Push to your fork: `git push origin feature/your-feature`.
5. Open a Pull Request against `main`.

Please ensure all existing tests pass and add new tests for any new behaviour.
