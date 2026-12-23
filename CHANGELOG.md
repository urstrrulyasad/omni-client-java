# Changelog

The Java project and immutable preview artifacts have moved to this dedicated repository. The original artifact coordinates and bytes are unchanged. This organizational migration is not a new code release.

## 0.1.0-preview.2 — 2026-12-23

- Extended tested single-artifact Spring Boot compatibility to 2.5–2.7, 3.0–3.5 and 4.0–4.2.
- Added actual RestTemplate adapter with portable no-redirect JDK request factory, PATCH and raw numeric status handling.
- Added capability discovery and local unsupported results for missing native Spring APIs. AUTO chooses JDK for small requests on pre-RestClient Spring.
- Added legacy auto-configuration metadata, Spring status API bridge, and Reactor Netty fallback for Spring 5 WebClient.
- Expanded CI and installed-artifact integration and security scan matrix. Java 17 remains the minimum.
- Published separately from preview.1; no change to its artifact bytes.

## 0.1.0-preview.1 — 2026-12-23

First preview: unified HTTP/gRPC facade, adaptive payload routing, four HTTP adapters, security defaults, Spring Boot 3.5 and 4.x integration tests, and GitHub-hosted Maven artifacts.
