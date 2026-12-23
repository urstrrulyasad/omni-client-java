# Compatibility and verification — 0.1.0-preview.2

Verification date: 23 December 2026. Recommended default: Spring Boot **4.2.1** ([Spring Boot project](https://spring.io/projects/spring-boot/)) or a currently supported security-patched Spring platform.

| Spring Boot | Spring Framework generation | Consumer integration tests | OSV-flagged coordinates |
|---|---|---:|---:|
| 2.5.15 | 5.3 | 23 passed | 23/61 |
| 2.6.15 | 5.3 | 23 passed | 23/61 |
| 2.7.18 | 5.3 | 23 passed | 22/61 |
| 3.0.13 | 6.0 | 23 passed | 20/63 |
| 3.1.12 | 6.0 | 23 passed | 21/62 |
| 3.2.12 | 6.1 | 23 passed | 22/62 |
| 3.3.13 | 6.1 | 23 passed | 20/62 |
| 3.4.13 | 6.2 | 23 passed | 19/62 |
| 3.5.16 | 6.2 | 23 passed | 13/62 |
| 4.0.11 | 7.0 | 23 passed | 3/66 |
| 4.1.4 | 7.0 | 23 passed | 0/66 |
| 4.2.1 | 7.1 | 23 passed | 0/66 |

The same starter JAR, built once on the current Boot 4.2.1 dependency set, was installed and consumed by each of the twelve projects. The tests run against the artifact with the consumer's own BOM, not a recompiled version of the starter. They cover live loopback HTTP response codes (including nonstandard numeric statuses), all available HTTP client APIs, RestTemplate PATCH, payload and response bounds, custom adapters, gRPC round trips and metadata/status handling, explicit unavailable transport handling, automatic routing, security controls, and real Spring Boot auto-configuration discovery. 276 consumer-test executions passed with no skips/failures. Modern source build also passed 22 tests.

| Capability | Boot 2.5–2.7 | Boot 3.0–3.1 | Boot 3.2–4.2 |
|---|---|---|---|
| AUTO small HTTP | JDK | JDK | RestClient |
| Explicit RestClient | Unavailable (fails locally) | Unavailable (fails locally) | Yes |
| RestTemplate | Yes | Yes | Yes in tested versions |
| WebClient backend | Reactor Netty | JDK connector | JDK connector |
| Apache HC5, JDK, custom adapter, unary gRPC | Yes | Yes | Yes |
| Automatic bean discovery | Legacy spring.factories | AutoConfiguration.imports | AutoConfiguration.imports |

**Java requirements:** The starter targets Java 17; Java 8/11 binaries are not provided. Local testing used OpenJDK 21.0.13.1 and Maven 3.9.12, with source/target 17 rather than --release because the provisioned JDK lacks ct.sym. Boot 2.5.15's [official JVM range](https://docs.spring.io/spring-boot/docs/2.5.15/reference/html/getting-started.html) stops at Java 18; the successful local Java 21 run does not establish official Boot/JVM support. Boot 2.7.18 [supports up to Java 21](https://docs.spring.io/spring-boot/docs/2.7.18/reference/html/getting-started.html). Use Java 17 for older Boot releases; use a JVM supported by the app's selected platform. The CI matrix runs consumer tests on Java 17 and modern root builds on Java 17, 21 and 25, using the normal --release 17 compiler guard. CI outcomes are distinct from the local evidence.

Versions before 2.5, Java below 17, and other untested patch levels are not claimed supported. Older OSS lines are out of maintenance; e.g. [3.3.13](https://spring.io/blog/2025/06/19/spring-boot-3-3-13-available-now/) and [3.4.13](https://spring.io/blog/2025/12/18/spring-boot-3-4-13-available-now/) were their final OSS releases. Functional compatibility is not a security endorsement. See [security assessment](../SECURITY.md) and [full advisory findings](audit-results.json).
