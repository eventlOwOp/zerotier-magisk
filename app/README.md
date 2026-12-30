# Android controller (Kotlin + Compose)

This is a native Android controller for the ZeroTier Magisk module. The previous
Flutter controller was removed. It requires no root permission. Its optional
experimental LAN controls send a request to the module, which validates the
interfaces and owns any privileged firewall changes.

## Requirements and build

Install JDK 17 and Android SDK Platform 37.1 (API 37 minor 1) with Build Tools
37.0.0. `ANDROID_HOME` or `ANDROID_SDK_ROOT` should point at the SDK. From this
directory, build and test with the Gradle wrapper:

```sh
cd app
./gradlew --no-daemon testDebugUnitTest assembleDebug
```

The wrapper is pinned to Gradle 9.6.1, AGP 9.5.3 and Compose compiler 2.2.21.
The first build may fetch dependencies. `local.properties` can point to the SDK
if `ANDROID_HOME` is not set. Debug APK: `app/build/outputs/apk/debug/app-debug.apk`.

`assembleRelease` creates an **unsigned** release APK. `build-app.yml` runs the
unit tests and uploads it as a CI artifact; it does not publish a release.
The published controller is signed outside CI with the new, separately stored
signing key. The old Flutter app key is lost, so upgrading from the old
controller requires uninstalling it first. Keep the new key safe for future
upgrades; it is not stored in this repository or in GitHub Secrets. To sign a
release locally, pass `-PztReleaseKeystore=/path/key.p12`,
`-PztReleaseStorePassword=...`, `-PztReleaseKeyAlias=...` and
`-PztReleaseKeyPassword=...` (or their `ORG_GRADLE_PROJECT_...` environment
variable equivalents) to `assembleRelease`. Never commit the key or passwords.

## Compatibility and data flow

The package is still `com.eventlowop.zerotier_magisk_app`. The module copies its
token and creates its command file at the app's private `app_flutter/run` directory
(see `magisk/lib.sh`), not on shared external storage. The controller reads
`run/authtoken` and sends `X-ZT1-Auth` to `http://127.0.0.1:9993`. Redirects,
proxies and non-loopback hosts are not used. The token is not stored elsewhere
or shown in the UI. A localhost HTTP response is a trusted control-plane
boundary; other apps with access to the module's own token can already control
it directly.

Joining uses `PUT /network/<16-hex-id>`, leaving uses `DELETE /network/<id>`.
Start/stop/restart are sent through the module command file; they are requests,
not proof the daemon changed state. On current Android images this is a regular
file written under an exclusive lock, not a blocking FIFO. The UI refreshes from the API after a request. A local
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
- API parsing tolerates missing fields, stale or inconsistent values. Command
  checks avoid blocking on a removed or replaced file. The release build uses
  R8 without a debug signing fallback.

## Experimental LAN to LAN (default off)

The **LAN link** tab selects one existing `zt*` interface and one existing
hotspot IPv4 interface. It asks for explicit confirmation, then sends
`lan-on <request> <zt-iface> <hotspot-iface>` to the module. `lan-off` and
`lan-teardown` are separate authenticated requests. The app has no root
permission; the module checks interface names/existence, configured CIDR,
IPv4 forwarding, and the actual rules before reporting **Active**.

The module owns only `ZTLAN_NAT` in the `nat` table and `ZTLAN_FWD` in the
`filter` table, plus their jumps from `POSTROUTING`/`FORWARD`. It does not
change forwarding sysctl or VPN routing policy. IPv4 forwarding must already be
enabled. Only IPv4 is supported. It does not identify devices by SSID or vendor
interface name; choose the hotspot interface from detected candidates.

The off choice persists in the module and the opt-in choice is restored on
boot. A link that temporarily disappears removes the forwarding/NAT rules and
rechecks until both interfaces return; the app shows **Waiting**. A failed
cleanup is reported as an error instead of claiming the feature is off.
Teardown removes the named chains and jumps (and stops the monitor) without
flushing unrelated firewall tables. Module uninstall attempts teardown first
and keeps its recovery scripts if it cannot confirm cleanup. Updating the
module disables the experiment; re-enable it explicitly after updating.

This has been tested with real netfilter rules and dummy `zt*`/hotspot
interfaces in an isolated Android 15 emulator, **not** on a real hotspot or
modem. Routers, ROM tethering hooks, IPv6, the interface after sleep and actual
client-to-subnet connectivity need device testing. This is not the original
PR #17 patch; its unbounded monitor, unsafe lifecycle and vendor-name guessing
were replaced by this explicit opt-in protocol.

## Deliberately not added

- General-purpose route editing, arbitrary firewall rules or local config file
  editing. Only the explicit, scoped LAN control above is allowed to change
  module-owned rules.
- A remote management API or cloud service. The controller remains local.
- In-app self-update or an automatic enable-on-boot choice. CI artifacts are
  unsigned; a published APK needs separate signing and device testing.
