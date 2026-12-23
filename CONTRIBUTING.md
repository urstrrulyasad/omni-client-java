# Contributing

Contributions are welcome. Open an issue describing the use case, transport, contract/security implications and an example. Keep source changes focused on the Java starter.

1. Fork and create a branch.
2. Use JDK 17 or newer and Maven 3.9+. Run `mvn clean verify`.
3. Build/install the default starter once using `mvn clean install`. For compatibility, run `mvn -f examples/consumer/pom.xml -Dspring-boot.version=2.7.18 clean test` and each version listed in the compatibility document. These runs test the same artifact against consumer BOMs; do not compile the modern source against older Spring APIs.
4. Add integration tests for every supported transport affected, including failures, timeouts, payload limits and independent routing.
5. Avoid logging payloads, auth headers or credentials. Do not introduce implicit retries, redirects or trust-all TLS.
6. Update README/docs for API and config changes. Open a pull request with test results and limitations.

Do not include customer data, corporate code, tokens or private endpoints. All contributions to this starter are under Apache-2.0. Report suspected vulnerabilities as described in SECURITY.md.
