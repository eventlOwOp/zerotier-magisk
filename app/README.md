# Android controller (Kotlin + Compose)

This is a native Android controller for the ZeroTier Magisk module. The previous
Flutter controller was removed. It requires no root permission and makes no
changes to the module's shell scripts or ZeroTier configuration files.

## Requirements and build

Use the shared Android toolchain described in
`/Users/yyb/Documents/deepseek-harness/env/README.md`. Load it into the current
shell, then build from this directory. Do not install or source Flutter.

```sh
. /Users/yyb/Documents/deepseek-harness/env/bin/android-env.sh
cd app
./gradlew --no-daemon testDebugUnitTest assembleDebug
```

The wrapper is pinned to Gradle 9.6.1, AGP 9.5.3 and Compose compiler 2.2.21.
The first build may fetch dependencies.
The Gradle cache is shared; this project has no project-specific virtualenv or
local SDK copies. `local.properties` is optional if the environment script is
loaded. Debug APK: `app/build/outputs/apk/debug/app-debug.apk`.

`assembleRelease` creates an **unsigned** release APK. It is not a replacement
for the published signed controller: retain the original signing key for
upgrades. `build-app.yml` runs the unit tests and uploads the unsigned release
as an artifact; it does not publish a release.

## Compatibility and data flow

The package is still `com.eventlowop.zerotier_magisk_app`. The module copies its
token and creates its FIFO at the app's private `app_flutter/run` directory
(see `magisk/lib.sh`), not on shared external storage. The controller reads
`run/authtoken` and sends `X-ZT1-Auth` to `http://127.0.0.1:9993`. Redirects,
proxies and non-loopback hosts are not used. The token is not stored elsewhere
or shown in the UI. A localhost HTTP response is a trusted control-plane
boundary; other apps with access to the module's own token can already control
it directly.

Joining uses `PUT /network/<16-hex-id>`, leaving uses `DELETE /network/<id>`.
Start/stop/restart are sent to the module FIFO; they are requests, not proof the
daemon changed state. The UI refreshes from the API after a request. A local
API failure does not imply that the daemon stopped. The controller never asks
for root.

## What changed from the Flutter UI

- A dashboard with a prominent connection state, clearer node details, and
  start/restart/stop controls that explain they are handled by the module.
- Networks now show their assigned addresses and distinguish authorized,
  awaiting-configuration and access-denied states instead of only listing IDs.
  IDs are normalized and validated before creating a request path.
- Peers have their version, latency, direct/relayed state, preferred path and
  last receive activity, with search and a relay-only filter.
- Refresh actions, explicit loading/empty/error states,
  persistent system/light/dark theme preference and localized Chinese/English
  text. The visual system takes neutral hierarchy, restrained status colors
  and compact, readable cards from the CardPick design, without copying its
  camera-specific code or dependencies.
- API parsing tolerates missing fields, stale or inconsistent values. FIFO
  checks avoid blocking on a removed or replaced file. The release build uses
  R8 without a debug signing fallback.

## Deliberately not added

- Editing routes, firewall rules or local config files; changing module-wide
  behavior requires a separate explicit control protocol and a rollback plan.
- LAN-to-LAN forwarding or PR #17; it is optional, privileged, device-dependent
  and still needs an idempotent firewall lifecycle.
- A remote management API or cloud service. The controller remains local.
- A published APK. CI artifacts are unsigned and device behavior still needs
  real-module testing.
