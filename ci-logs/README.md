# CI evidence logs

Written automatically by `.github/workflows/build-apk.yml` so build/test results are reviewable
from a phone without downloading Actions artifacts.

- `apk-info.log` — `aapt2` badging + permissions of the freshly built debug APK (written on every run).
- `api-smoke.log` — live smoke test of the deployed backend (`BASE_URL` / `api_base` input).
- `build.log` — Gradle output, written **only when the APK build fails**.
