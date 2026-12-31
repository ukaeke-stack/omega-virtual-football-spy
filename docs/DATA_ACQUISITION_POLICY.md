# OMEGA Virtual Football Spy — Data Acquisition Policy

## Chosen primary route: permitted public-page observation

OMEGA's purpose is to observe virtual-football events, preserve evidence and build a reliable historical dataset. The default research direction is therefore **permitted observation of publicly accessible website pages**, not undocumented bookmaker endpoints.

The Android connector may request a URL explicitly configured by an operator and inspect the response body that the public page returns. The current implementation extracts only explicit virtual-football `SportsEvent` JSON-LD records. A generic real-world `SportsEvent` is not sufficient evidence that an event is virtual.

### Acquisition order

1. **Official or explicitly authorised API/feed** — use when the platform actually provides permission and the operator has valid credentials or an authorised public endpoint.
2. **Permitted public-page observation** — preferred no-key route. The operator supplies the public page URL and explicitly enables metadata extraction. Only openly returned page content is inspected.
3. **Manual CSV/JSON import** — fallback for data that cannot be retrieved automatically, with validation, provenance and duplicate controls.
4. **Undocumented endpoints** — excluded from production acquisition. The old SportyBet GitHub project is only an unverified research lead. It does not establish permission, endpoint stability, completeness or correctness.

## Hard access boundaries

- Do not bypass login, authentication, CAPTCHA, anti-bot challenges, rate limits, paywalls or access restrictions.
- Treat HTTP 401 as authentication required; 403 as access restricted; 429 and server errors as temporary unavailability.
- Do not probe guessed/private app endpoints, replay hidden requests, impersonate internal clients, extract session tokens or circumvent platform controls.
- Do not follow redirects to unvalidated destinations. Reject private, loopback, link-local and metadata-service addresses at DNS resolution and connection time.
- Respect configured request limits and stop/back off when a source refuses or throttles requests.
- Do not claim that a page is a verified data feed merely because it returns HTTP 200.

## Evidence and status semantics

- `HTTP_REACHABLE` means the configured public page responded. It does not mean match data was extracted.
- `DATA_VERIFIED` requires explicitly virtual football evidence, a supported event structure and successful validation.
- Public-page observation is anonymous unless a separately authorised access method is explicitly configured. It must not be reported as successful API authentication.
- A public page extraction is not an API endpoint response. Keep `websiteReachable=true` and `endpointReachable=false`.
- Preserve the source URL, content fingerprint, observation time, raw payload and validation outcome with every imported observation.
- Never promote synthetic test data into production history or model training.
- If the page is JavaScript-rendered and exposes no supported structured event data in its public response, report `HTTP_REACHABLE` with no verified records. Do not infer fixtures from generic page text or invent a hidden feed.

## Current implementation boundary

The Android observer currently supports publicly returned JSON-LD `SportsEvent` records only when the object contains explicit virtual/eFootball/simulated-football evidence and team identity. It does not execute website JavaScript, log in, or reverse-engineer undocumented network calls. A page that does not expose this supported structure remains reachable but not data-verified.

Future parser extensions must be based on openly rendered/public markup, documented schemas or expressly authorised feeds, and must include fixtures for false-positive real-world events, malformed payloads, access restrictions and source changes.
