# 0002. Each user brings their own Personal API key; no server

**Status:** Accepted

**Date:** 2026-12-10

## Context

Garmin's Personal API gives a person access to their **own** Garmin Connect data with a key they create in Garmin
Connect. The terms are for personal, non-commercial use; a key must not be shared. A shared app key or a Saltboard
server would need a business agreement with Garmin, would hold everyone's health data, and would make the project an
operator with data-protection duties.

## Decision

- Saltboard never ships a key. Each user creates their own key and pastes it into the app; the app exchanges it
  directly with `personal.connectapi.garmin.com` for a short-lived token.
- There is no Saltboard server, account or proxy. The key is stored only on the phone, encrypted with an Android
  Keystore key (AES-256-GCM, StrongBox when available).
- The app is read-only: only `GET` requests and the token exchange.

## Consequences

- The project processes no user data; the privacy model stays simple (`PRIVACY.md`).
- Every user must create a key and renew it when it expires; the README and Login explain how.
- The app must respect Garmin's API: cache first, never refetch a settled day, stop on HTTP 429 (ADR 0006).
- Whether an open-source client used this way is within the Personal API terms is an open question
  that is being clarified with Garmin directly.
