<div align="center">

<img alt="ZeroTier for Magisk Icon" src="https://github.com/eventlOwOp/zerotier-magisk/blob/master/images/icon.png" width="128" />

# ZeroTier for Magisk

[[中文](https://github.com/eventlOwOp/zerotier-magisk/blob/master/README_ZH.md) | English]

</div>

**Run zerotier in the background after booting!**

**No conflicts with other Android VPN service!**

**Use Android App to control ZeroTier**

**Support for Private Root Servers**

## Requirements

1. a version is built with Android NDK Toolchain, supporting api 28 (Android 9.0) and above.

2. another version is build with GCC toolchain, linking to Linux Syscalls statically

Unofficial planet supported; SSO (zeroidc) supported in the version built with GCC for AArch64

AArch64 suppots ARMv8-A and above; Arm version supports ARMv7-A (compiling with `-march=armv7-a`)

## Installation

1. Download magisk module zip file from github release; install.
2. Download controller app apk file from github release; install.
3. Reboot your phone.
4. Open controller app; enter your 16-character network id; join.
5. Enjoy 😋

## Usage

### Use Private Root Servers

Replace `/data/adb/zerotier/home/planet` with your own `planet` file.

### Experimental LAN to LAN (default off)

Install a module with `lan.sh` and the native controller. In the app's **LAN link** tab, choose an existing `zt*` interface and a hotspot interface with an IPv4 address, then explicitly confirm. The feature is off by default and does not guess a hotspot interface from a vendor prefix.

Only IPv4 NAT and forwarding between the chosen interfaces are added. IPv4 forwarding must already be enabled; global sysctl, VPN policy routing and unrelated firewall rules are not changed. Actual routed client traffic, IPv6, vendor tethering hooks and sleep behavior have not been tested on a physical device. A failed or unknown state must not be treated as off.

Turning it off removes only the owned `ZTLAN_NAT` and `ZTLAN_FWD` chains and their jumps and stops the monitor. If an interface disappears, forwarding rules are removed and the configured choice is retried when it returns. The enabled choice is restored on reboot. A module update disables the experiment, requiring another explicit enable. Uninstall tries to clean up first and preserves the recovery scripts if cleanup cannot be confirmed.

### Controller App

Does not need root privilege. The controller is a native Kotlin + Jetpack Compose app.

| Feature | Supported? |
| :--- | :--- |
| status, node address and version | ✅ |
| start / stop / restart | ✅ |
| join / leave network, assigned addresses and authorization state | ✅ |
| peer details, latency, relay and preferred path | ✅ |
| search, light / dark / system theme, English / 中文 | ✅ |
| join / leave planet | ❎ |
| experimental LAN to LAN (IPv4, manually opt-in) | ✅ |

[![Native controller: four main screens](images/app-overview-en.png)](images/app-overview-en.png)

[LAN to LAN states](images/app-lan-en.png) · [original-size screenshots](images/)
Screenshots are from an Android 15 emulator with a mock local API and virtual interfaces, not a live ZeroTier network.

> Updating from the old controller? The previous signing key is lost. The new release uses a new key, so Android requires uninstalling the old app before installing the new one. This removes the old app's local preferences; it does not remove your ZeroTier networks or module configuration.

### Command line tools

Use `zerotier.sh` to start/stop or inspect status.

`Usage: zerotier.sh {start|stop|restart|status}`

Use `zerotier-cli / zerotier-idtool` for ZeroTierOne command line operations.

(`zerotier-one` not copied to `/system/bin`)

## Files

```
/data/adb/zerotier
├── home                                    # zerotier-one home directory
│   ├── authtoken.secret                    # zerotier-one http interface authtoken
│   ├── zerotier-one.pid                    # zerotier-one pid
│   ├── zerotier-one.port                   # zerotier-one port
│   └── ...
├── lib                                     # only in NDK compiled module
│   └── libc++_shared.so                    # NDK dynamic library
├── run
│   ├── daemon.log                          # service.sh log
│   ├── pipe                                # named pipe to interact with service.sh
│   ├── zerotier.log                        # zerotier-one log
│   └── ...
├── zerotier-cli -> zerotier-one            # zerotier-one command line interface
├── zerotier-idtool -> zerotier-one         # zerotier-one id tool
├── zerotier-one                            # zerotier-one executable
└── zerotier.sh
```

all the scripts and binaries are placed in `/data/adb/zerotier/`, and all copied to `/system/bin` (in PATH) to be executed directly (except `zerotier-one`)

`zerotier.sh` uses a command pipe to communicate with `service.sh`, preventing ZeroTier to start as a subprocess of Shell.

log files are placed in `run`, `daemon.log` for `service.sh` and `zerotier.log` for ZeroTierOne.

## Build binaries yourself

refer to `.github/workflows/build-modules.yml` (module) and `.github/workflows/build-app.yml` (app).

## Notes

After 1.14.0, ZeroTierOne has introduce `multi-core concurrent packet processing`, which requires `pthread_setaffinity_np`.

However, for NDK, `pthread_setaffinity_np` won't be available until API level 36, Android 16. (refer to https://android.googlesource.com/platform/bionic/+/master/libc/include/pthread.h)

So in the NDK bulid version, it is replaced by the combination of `pthread_gettid_np` from `<pthread.h>` and `sched_getaffinity` from `<sched.h>`.

## Using your phone as router, want LAN to LAN mapping?

The experimental **LAN link** tab now has an explicit opt-in flow inspired by
[ThermalEng's original PR #17](https://github.com/eventlOwOp/zerotier-magisk/pull/17). Thank you for the contribution and the original Samsung hotspot testing! The original patch was not merged directly: the new implementation validates the chosen interfaces, uses owned firewall chains and reports failure/waiting states. See [Experimental LAN to LAN](#experimental-lan-to-lan-default-off) above.

## Source channels and builds

One **Actions → build modules → Run workflow** run can build `both` channels, or just `stable` / `nightly`:

- **stable** uses the GitHub **latest published, non-prerelease** ZeroTierOne release: the resolver reads its tag and commit, then downloads that commit's source archive. It never checks out the default development branch. Artifacts use names such as `zerotier-magisk-v1.16.2-aarch64-ndk.zip`.
- **nightly** tracks ZeroTierOne's GitHub default branch (`dev` at the time of writing). Its artifacts and module version include the UTC build date and short upstream commit, e.g. `zerotier-magisk-nightly-20261230-899352e-aarch64-ndk.zip` / `v1.16.2-nightly.20261230.899352e`. This is a manually triggered snapshot, not a schedule.

Each channel builds AArch64 / ARM NDK, AArch64 / ARM GCC and AArch64 GCC SSO modules. The bundle artifact includes `source.txt` in every zip (channel, upstream commit, source link and module commit) and `SHA256SUMS.txt` for the set. An upstream source change or failed module patch fails that job; do not assume a workflow named “build” means every future nightly is compatible.

The controller app is still built separately by **build app**. Neither workflow creates a Release or tag automatically. The stable workflow builds the latest upstream release at run time; to rebuild a specific older release, check out this repository at the commit that pinned it or dispatch from a branch with that resolver pinned. Source archives, not the latest `dev` source, are used for stable.
