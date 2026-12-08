# Changelog

All notable changes to **ZEUS** will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [1.0.0] - 2026-12-08

### Added
- Multi-module Clean Architecture (`:app`, `:core:*`, `:feature:*`, `:benchmark`)
- Pluggable `DebridProvider` implementations for TorBox, Real-Debrid, AllDebrid, Premiumize, Debrid-Link, Offcloud, plus `MockDebridProvider`
- Android Keystore AES-256-GCM credential vault and zero-secret HTTP logging redaction
- Olympus Material 3 design system (Obsidian, Marble, Gold, Lightning Cyan, Crimson) with Cinzel, Inter, Manrope, and Amiri Arabic RTL typography
- Room database with Paging 3 library and transfers, Proto DataStore settings, and WorkManager HTTP Range resumable downloads
- Media3 ExoPlayer with gesture brightness/volume, double-tap seek, PiP, subtitles, speed control, and resume position tracking
- Full English and Arabic (RTL) localization
- Automated GitHub Actions CI, Release, CodeQL, PR checks, and Dependabot configuration
