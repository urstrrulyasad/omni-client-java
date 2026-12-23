# Security policy and verification

## Reporting

For a suspected security issue, use GitHub's private vulnerability reporting if enabled, or open a minimal issue asking for a private channel without including exploit details, tokens or sensitive data. This is an early open-source preview; no formal SLA or security certification is promised.

## Defensive controls

- Default deny for HTTP origins, exact scheme/host/effective port matching, HTTPS by default with the JVM's standard hostname/certificate checks. HTTP must be explicitly enabled. User info, fragments and non-HTTP schemes are blocked.
- HTTP redirects are not followed; library never automatically retries via another client/protocol. Apache automatic retries, cookies and decompression are disabled; legacy Reactor Netty redirects and retry are disabled. RestTemplate uses the shared JDK client rather than HttpURLConnection. Underlying JDK behavior and application gRPC channel retry configuration are not fully controlled by the facade.
- Reject CR/LF and other control characters, non-token header names, framing/hop-by-hop and proxy authorization headers.
- Bounds for serialized HTTP request, raw HTTP response and gRPC message size. Bounded dispatch workers, no waiting queue, deadline and best-effort cancellation. Oversized response bytes are discarded. The caller's objects and trusted conversion code are outside the memory bound.
- RPC metadata is explicit ASCII allowlist; unknown metadata fails locally. gRPC channel TLS, identity, retry and network controls belong to the application.
- Native status codes and local failures are separated. No automatic replay after ambiguous timeout/error. No automatic payload logging; response toString intentionally omits headers and payload.
- No Java native object deserialization of network payloads, no Jackson polymorphic default typing enabled.

## Tests and supply-chain audit (23 Dec 2026)

Local integration/behavior testing in preview.2: 22 root tests and 23 tests on each of twelve independent consumer BOMs, 276 consumer executions. Includes origin and header injection rejection, redirect protection, response/request bounds, saturation, timeout without replay, metadata forwarding, status/error preservation, RestTemplate PATCH, and log redaction. See [compatibility](docs/COMPATIBILITY.md).

Resolved Maven compile/runtime coordinates, including transitives but excluding test dependencies, optional annotation processor and our own artifact, were submitted to [OSV querybatch](https://google.github.io/osv.dev/post-v1-querybatch/). Classifier variants were deduplicated by Maven package and version. Preview.1 fixed the Guava advisory [GHSA-xxph-c9ww-hj94](https://osv.dev/vulnerability/GHSA-xxph-c9ww-hj94) by pinning 33.7.2-android; that fix remains. Preview.2 adds Reactor Netty as a fallback for Spring Framework 5, and the audit covers the expanded runtime graph: 378 unique package-version coordinates across 12 consumer builds.

| Consumer platform | Coordinates with OSV matches |
|---|---:|
| 4.2.1 | 0/66 |
| 4.1.4 | 0/66 |
| 4.0.11 | 3/66 |
| 3.5.16 | 13/62 |
| 3.4.13 | 19/62 |
| 3.3.13 | 20/62 |
| 3.2.12 | 22/62 |
| 3.1.12 | 21/62 |
| 3.0.13 | 20/63 |
| 2.7.18 | 22/61 |
| 2.6.15 | 23/61 |
| 2.5.15 | 23/61 |

Each flagged coordinate has at least one OSV advisory; these are **not counts of unique CVEs**. Older Spring BOMs resolve vulnerable Spring, Jackson, Reactor/Netty, Apache and other packages. Compatibility does not fix their inherited vulnerabilities or make the old platforms suitable for production. Use a supported patched platform, preferably the current version, and scan the entire final application. A consumer BOM can override transitive versions. The audit does not establish exploitability or absence of unknown issues.

The full machine-readable findings are in [audit-results.json](docs/audit-results.json). This checks catalogued package-version advisories, not exploitability or absence of unknown issues. An application BOM may override dependency versions, so rescan your final application. Run `mvn dependency:list -DincludeScope=runtime -DoutputFile=runtime-deps.txt` then `python3 tools/audit-runtime.py runtime-deps.txt` (sends dependency coordinates to OSV).

## Remaining risks and scope

- Origin checks are not a complete SSRF defense: trusted DNS may change, approved hosts may be compromised, and application-provided adapters/channels may bypass policy. Enforce service-level egress, DNS/proxy policy, mTLS where needed, and never let untrusted callers choose arbitrary targets.
- Response body checks are not a hard cap on total JVM memory (allocation copies, codecs, metadata, request object size, decoder work, and transport buffers). Configure limits and concurrency with load testing. Timeout does not guarantee a remote server stopped work.
- No testing of live third-party servers, production TLS/mTLS, proxy behavior, DNS rebinding, fuzzing, throughput, distributed failures, streaming, or exhaustive penetration tests.
- No guarantee of exactly-once, no certification and no claim of vulnerability-free software. The test suite and scan do not cover build plugins, consumer-specific dependencies, or the JDK.
- GitHub-hosted preview artifacts are checksum-verified but not signed; use an approved artifact repository for production and verify the release files and commit. Maven Central signing/namespace verification is a future step.
