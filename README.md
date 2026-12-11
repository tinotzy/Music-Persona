# Music Persona

Native Android music player (Kotlin · Jetpack Compose · Media3 ExoPlayer) with a catalogue
discovery layer served by a Vercel serverless backend.

| Part | Path | Status |
| --- | --- | --- |
| Android app | `app/` | Builds a debug APK in GitHub Actions |
| Backend | `api/index.js` | Deployed on Vercel (Node 20 serverless function) |
| Tests | `app/src/test`, `scripts/` | JVM unit tests + API contract/smoke tests |

---

## What the app does

### Local library (fully functional)
- MediaStore scan of every audio file the device exposes (`IS_MUSIC`, > 15 s), with title,
  artist, album, duration and album artwork.
- Search across title/artist/album, plus **Songs / Albums / Artists / Favourites** sections.
- Play, pause, next, previous, seek, **shuffle**, **repeat off / all / one**.
- Persistent queue with reorder, remove, "play next", "add to queue", restored on next launch.
- Background playback through a `MediaSessionService`: notification with transport controls,
  lock-screen controls, audio focus, headphone disconnect handling, wake lock.
- Playlists created/renamed/deleted locally; favourites list; everything stored in
  `SharedPreferences` (JSON) — no account, no cloud, no data leaves the device.
- Android 13–15 permissions (`READ_MEDIA_AUDIO`, `POST_NOTIFICATIONS`) with graceful denial states.

### Online catalogue (metadata)
Served by `api/index.js`, surfaced in the **Jelajah / Discover** tab:

| Action | Endpoint | App surface |
| --- | --- | --- |
| Song / video / album / artist / playlist search | `?action=search&q=…&filter=all\|songs\|videos\|albums\|artists\|playlists` | Discover search with filter chips |
| Track metadata | `?action=track&id=<id or url>` | detail data for a song |
| Album / artist / playlist detail | `?action=detail&id=<browseId>` (also `album`, `artist`, `playlist`) | Detail screen |
| Trending / home shelves | `?action=home` (also `charts`, `explore`, `new_releases`, `moods`) | "Trending di YouTube Music" carousels |
| Lyrics | `?action=lyrics&title=…&artist=…` | Lyrics card in Now Playing + lyrics sheet |
| Free/CC audio search | `?action=archive&q=…` | "Audio gratis — Internet Archive" |
| Free/CC album detail | `?action=archive_item&id=…` | Free audio screen |
| Audius search | `?action=audius&mode=search&q=…` | "Audius" shelf on Discover, streamed in-app |
| Audius trending | `?action=audius&mode=trending&limit=20` | default Audius shelf |
| Audius track | `?action=audius_track&id=<trackId>` | single-track refresh |
| Health | `?action=health` | Settings → "Uji koneksi" |

### Legal online playback
- **Playable inside the app:** Internet Archive items that are published as free /
  Creative-Commons audio. The backend returns direct HTTPS `streamUrl`s that ExoPlayer streams.
- **Playable inside the app:** [Audius](https://audius.co) tracks. Audius publishes a key-free
  public discovery API and explicitly allows third-party apps to stream the catalogue, so the
  shelf on **Jelajah → AUDIUS** searches, plays, queues and skips tracks with the same player used
  for local files. The backend route is `?action=audius`; when the deployment is unreachable the
  app calls `discoveryprovider.audius.co` directly (public, no key, no account) so streaming keeps
  working — nothing secret is embedded either way.
- **Not playable inside the app (by design):** YouTube Music catalogue items. The backend never
  resolves, proxies or bundles YouTube audio streams — that would bypass platform access controls
  and breach YouTube's Terms of Service. The app therefore shows YouTube Music catalogue metadata
  and offers an explicit **"Buka di YouTube Music"** action that hands playback to the official app.
  No fake player buttons, no "streaming" claims that do not hold.
- Lyrics are fetched from the community database [lrclib.net](https://lrclib.net) and attributed in
  the UI.

---

## Backend

`api/index.js` is a single Vercel serverless function (Node 20, Web `fetch`):

- InnerTube (`WEB_REMIX`) client for YouTube Music metadata; the public web key and client
  version are read from `music.youtube.com` at runtime and cached in memory (20 min), with a
  built-in fallback key so a markup change cannot take the API down. A 400/403 triggers one
  session refresh + retry.
- Every query parameter is validated; failures return a predictable envelope
  `{ "status": <http>, "error": "...", "hint": "..." }` and success returns
  `{ "status": 200, "source": "...", "data": {...} }`.
- All upstream calls are time-boxed (`AbortSignal.timeout`), responses cached per route
  (search/detail 5 min, feeds 10 min, lyrics 30 min), `Access-Control-Allow-Origin: *`,
  `OPTIONS` preflight handled, no cookies/tokens/credentials stored.
- Runs in region `sin1` (Singapore) for low latency from Indonesia.

### Endpoints quick reference

```bash
BASE=https://<your-deployment>

curl "$BASE/api?action=audius&mode=trending&limit=5"
curl "$BASE/api?action=audius&mode=search&q=lofi"

curl "$BASE/api?action=health"
curl "$BASE/api?action=search&q=coldplay&filter=songs"
curl "$BASE/api?action=search&q=adele&filter=all"
curl "$BASE/api?action=detail&id=MPREb_<albumId>"
curl "$BASE/api?action=track&id=dQw4w9WgXcQ"
curl "$BASE/api?action=home"
curl "$BASE/api?action=lyrics&title=Yellow&artist=Coldplay"
curl "$BASE/api?action=archive&q=jazz"
```

### Run the backend locally

```bash
npm run dev                                   # http://0.0.0.0:3000/api?action=health
node scripts/smoke-test.js                    # local handler, validation paths
BASE_URL=https://<deployment> node scripts/smoke-test.js   # live deployment, full checks
```

---

## App configuration

The backend URL is baked in at build time via `DEFAULT_API_BASE` in `app/build.gradle.kts` and can
be overridden at runtime in **Pengaturan → Backend** (with a "Uji koneksi" button). No localhost
URLs, no secrets, no credentials in the APK.

---

## Build

CI (`.github/workflows/build-apk.yml`) runs on every push:

1. Backend job: `node --check` + local contract checks (health, validation, CORS).
2. APK job: JDK 17, generated Gradle wrapper (8.9), `assembleDebug`, JVM unit tests, APK
   verification, artifact upload, and a GitHub Release tagged `build-<n>` containing the APK for
   direct download from a phone.

Local build: `gradle :app:assembleDebug` (JDK 17, Android SDK 35).

Install on the device: download `app-debug.apk` from the workflow artifact or the GitHub Release,
allow installation from that source, and grant audio access on first launch.

---

## Current build & verification status

| Check | Where | Result |
| --- | --- | --- |
| Kotlin/Compose compilation | Actions → "Debug APK" job | ✅ passing (`Debug APK` job of the latest run) |
| JVM unit tests (`TrackFormattingTest`, `ApiResultTest`) | Actions → "Run unit tests" | ✅ passing |
| APK manifest/permissions assertions | Actions → "Verify APK" | ✅ passing — see `ci-logs/apk-info.log` |
| Backend syntax + local contract checks | Actions → "Backend contract checks" | ✅ passing |
| APK artifact + GitHub Release | Actions / Releases | ✅ latest `build-*` release → `app-debug.apk` (20.8 MB) |
| Live backend calls (YouTube Music search, track, lyrics, archive.org) | Actions → "Live API" job | ⚠️ blocked — the Vercel project is behind **Deployment Protection** (SSO), so unauthenticated clients (and the smoke job) get an HTML login page. See "Backend access" below. |

### Backend access (the one remaining external blocker)

The API is deployed and healthy (`framework: node`, function `api/index.js`, region `sin1`,
deployment `READY`), but the Vercel project enforces Vercel Authentication for every deployment
because the account is subject to Vercel's *"all deployments require login"* policy. The owner of
the Vercel account has to lift that in the dashboard:

> **Vercel → music-persona-api-prod → Settings → Deployment Protection**
> → turn **Vercel Authentication** off for this project (or add the domain under
> *Deployment Protection Exceptions*), then redeploy.

Once that is done the app needs no rebuild if `music-api.persona-ai.my.id` (already added to the
project) resolves; otherwise re-run the workflow with the `api_base` input pointing at the public
domain, or set the backend URL in **Pengaturan → Backend**. Until then the Discover tab shows a
clear error state ("Backend menolak akses (HTTP 401/403) — deployment masih dilindungi Deployment
Protection") instead of pretending to work. Local playback is unaffected, and **Audius streaming is
unaffected too**: when the backend is unreachable the app queries `discoveryprovider.audius.co`
directly (public API, no key, no account), so the online shelf keeps playing.

### What has *not* been verified

- Real-device playback (no Android device/emulator is attached to this environment). The APK is
  installed-and-launches ready, but audio output, notification controls and lock-screen controls
  need one manual run on the phone.
- Live YouTube Music catalogue responses, because of the protection wall above. The parsing code
  is written against the documented InnerTube shapes for `search`, `browse` and `player`/`next`
  and is exercised again automatically once the deployment is public (the "Live API" job).
