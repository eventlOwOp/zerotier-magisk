"""Adapt the upstream ZeroTierOne source archive to the module's cross builds.

Stable and nightly source archives use different Rust layouts. Every optional
patch checks for an anchor first; a failed required patch must stop the build
instead of silently producing a binary without the module's Android changes.
"""

from pathlib import Path


def replace_once(text, old, new):
    if text.count(old) != 1:
        raise ValueError(f"expected exactly one match for: {old!r}")
    return text.replace(old, new)


def replace_if_present(text, old, new):
    count = text.count(old)
    if count > 1:
        raise ValueError(f"ambiguous patch anchor ({count} matches): {old!r}")
    return text.replace(old, new) if count == 1 else text


def read(path):
    return (Path("ZeroTierOne") / path).read_text(encoding="utf-8")


def write(path, text):
    with (Path("ZeroTierOne") / path).open("w", encoding="utf-8", newline="") as f:
        f.write(text)


def configure(target):
    make = read("make-linux.mk")
    if target == "ndk":
        # NDK builds pass ZT_SSO_SUPPORTED=0 and do not have a Rust toolchain.
        # Stable uses zeroidc+smeeclient; newer nightly uses a rustybits crate.
        for prerequisite in ("$(ONE_OBJS): zeroidc smeeclient\n",
                              "$(ONE_OBJS): zeroidc rustybits\n"):
            make = replace_if_present(make, prerequisite, "")
    # The module embeds libc++ so the NDK binary does not depend on a copied
    # shared runtime or on the platform's C++ library via LD_LIBRARY_PATH.
    if "LDFLAGS+=-static-libstdc++" not in make:
        make = replace_once(make, "LDLIBS?=\n", "LDLIBS?=\nLDFLAGS+=-static-libstdc++\n")
    # Android clang may report armv7a or armv7a-linux-androideabi28.
    # GCC's arm-linux-gnueabihf reports arm; both need upstream's ARMv7 branch.
    normalized_arch = (
        'CC_MACH=$(shell $(CC) -dumpmachine | cut -d "-" -f 1)\n'
        'ifeq ($(CC_MACH),arm)\nCC_MACH=armhf\nendif\n'
        'ifeq ($(CC_MACH),armv7a)\nCC_MACH=armhf\nendif\n'
    )
    if normalized_arch not in make:
        make = replace_once(make, "CC_MACH=$(shell $(CC) -dumpmachine | cut -d '-' -f 1)\n",
                            normalized_arch)
    # The NDK cross-compiler rejects upstream's GCC-only -mfpu and -marm.
    make = replace_if_present(
        make,
        "override CFLAGS+=-mfloat-abi=hard -march=armv6zk -marm -mfpu=vfp -mno-unaligned-access -mtp=cp15 -mcpu=arm1176jzf-s",
        "override CFLAGS+=-march=armv7-a")
    make = replace_if_present(
        make,
        "override CXXFLAGS+=-mfloat-abi=hard -march=armv6zk -marm -mfpu=vfp -fexceptions -mno-unaligned-access -mtp=cp15 -mcpu=arm1176jzf-s",
        "override CXXFLAGS+=-march=armv7-a -fexceptions")
    # Link the per-ABI bundled libraries prepared by the workflow. Don't add
    # them to ONE_OBJS as well, or their symbols will be defined twice.
    linked_with_extra = "$(CORE_OBJS) $(ONE_OBJS) one.o $(EXTRA_DEPS) $(LDLIBS)\n"
    if linked_with_extra not in make:
        make = replace_once(make, "$(CORE_OBJS) $(ONE_OBJS) one.o $(LDLIBS)\n",
                            linked_with_extra)
    if target == "ndk":
        make = replace_if_present(
            make,
            "\tONE_OBJS+=ext/miniupnpc/connecthostport.o ext/miniupnpc/igd_desc_parse.o ext/miniupnpc/minisoap.o ext/miniupnpc/minissdpc.o ext/miniupnpc/miniupnpc.o ext/miniupnpc/miniwget.o ext/miniupnpc/minixml.o ext/miniupnpc/portlistingparse.o ext/miniupnpc/receivedata.o ext/miniupnpc/upnpcommands.o ext/miniupnpc/upnpdev.o ext/miniupnpc/upnperrors.o ext/miniupnpc/upnpreplyparse.o\n", "")
        make = replace_if_present(
            make, "\tONE_OBJS+=ext/libnatpmp/natpmp.o ext/libnatpmp/getgateway.o\n", "")
    else:
        # GCC cross-links against the host toolchain. Build target OpenSSL
        # through openssl-sys so no target-side libssl-dev is required.
        modern_rust = Path("ZeroTierOne/rustybits/src/lib.rs").is_file()
        manifest_path = "rustybits/Cargo.toml" if modern_rust else "rustybits/zeroidc/Cargo.toml"
        library = "librustybits.a" if modern_rust else "libzeroidc.a"
        manifest = read(manifest_path)
        manifest = replace_once(manifest, 'thiserror = "1"\n',
                                'thiserror = "1"\nopenssl-sys = { version = "=0.9.116", features = ["vendored"] }\n')
        write(manifest_path, manifest)
        make = replace_once(make, f"LDLIBS+=rustybits/target/release/{library} -ldl -lssl -lcrypto\n",
                            f"LDLIBS+=rustybits/target/aarch64-unknown-linux-gnu/release/{library} -ldl\n")
    write("make-linux.mk", make)

    if target == "ndk":
        tap = read("osdep/LinuxEthernetTap.cpp")
        # Android bionic does not expose pthread_setaffinity_np at our minimum API.
        tap = replace_once(tap, "#include <sys/utsname.h>", "#include <sys/utsname.h>\n#include <sched.h>")
        tap = replace_once(tap, "int rc = pthread_setaffinity_np(self, sizeof(cpu_set_t), &cpuset);",
                           "int rc = sched_setaffinity(pthread_gettid_np(self), sizeof(cpu_set_t), &cpuset);")
        write("osdep/LinuxEthernetTap.cpp", tap)

    osutils = read("osdep/OSUtils.cpp")
    osutils = replace_once(osutils, 'return std::string("/var/lib/zerotier-one");',
                           'return std::string("/data/adb/zerotier/home");')
    write("osdep/OSUtils.cpp", osutils)

    portmapper = read("osdep/PortMapper.cpp")
    # Upstream uses dlopen-based NAT-PMP on Android. The module does not ship
    # libjninatpmp.so; use the bundled implementation compiled for this ABI.
    portmapper = replace_once(portmapper,
        '#ifdef __ANDROID__\n#include "natpmp.h"\n#else\n#include "../ext/libnatpmp/natpmp.h"\n#endif',
        '#include "../ext/libnatpmp/natpmp.h"')
    write("osdep/PortMapper.cpp", portmapper)

    upnp = read("ext/miniupnpc/miniupnpc.h")
    # PortMapper uses UPNPDev without the struct keyword, unlike the bundled
    # headers. Add a typedef (not a macro: 'struct UPNPDev' must still parse).
    upnp = replace_once(upnp, "#ifdef __cplusplus\nextern \"C\" {\n#endif",
                        "#ifdef __cplusplus\nextern \"C\" {\n#endif\ntypedef struct UPNPDev UPNPDev;")
    write("ext/miniupnpc/miniupnpc.h", upnp)


if __name__ == "__main__":
    import sys

    target = sys.argv[1] if len(sys.argv) > 1 else "ndk"
    if target not in ("ndk", "gcc"):
        raise SystemExit("usage: patch.py [ndk|gcc]")
    configure(target)
