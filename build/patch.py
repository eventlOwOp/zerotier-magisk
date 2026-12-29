"""Prepare ZeroTierOne 1.16.2 for the module's GCC or Android NDK build."""

from pathlib import Path


def replace_once(text, old, new):
    if text.count(old) != 1:
        raise ValueError(f"expected exactly one match for: {old!r}")
    return text.replace(old, new)


def read(path):
    return (Path("ZeroTierOne") / path).read_text(encoding="utf-8")


def write(path, text):
    with (Path("ZeroTierOne") / path).open("w", encoding="utf-8", newline="") as f:
        f.write(text)


def configure(target):
    make = read("make-linux.mk")
    if target == "ndk":
        # The NDK build does not use Rust. Keep the target recipes for GCC, but
        # do not run them or attach them as prerequisites for Android.
        make = replace_once(make, "ifeq ($(ZT_SSO_SUPPORTED), 1)\nifeq ($(ZT_EMBEDDED),)\nzeroidc:",
                            "ifeq ($(filter android,$(shell $(CC) -dumpmachine)),)\nifeq ($(ZT_SSO_SUPPORTED), 1)\nifeq ($(ZT_EMBEDDED),)\nzeroidc:")
        make = replace_once(make, "endif\n\nifeq ($(ZT_CONTROLLER), 1)\nsmeeclient:",
                            "endif\nendif\n\nifeq ($(ZT_CONTROLLER), 1)\nsmeeclient:")
        make = replace_once(make, "$(ONE_OBJS): zeroidc smeeclient\n", "")
    # The module embeds libc++ so the NDK binary does not depend on a copied
    # shared runtime or on the platform's C++ library via LD_LIBRARY_PATH.
    make = replace_once(make, "LDLIBS?=\n", "LDLIBS?=\nLDFLAGS+=-static-libstdc++\n")
    # Android clang may report armv7a or armv7a-linux-androideabi28.
    # GCC's arm-linux-gnueabihf reports arm; both need upstream's ARMv7 branch.
    make = replace_once(make, "CC_MACH=$(shell $(CC) -dumpmachine | cut -d '-' -f 1)\n",
                        'CC_MACH=$(shell $(CC) -dumpmachine | cut -d "-" -f 1)\n'
                        'ifeq ($(CC_MACH),arm)\nCC_MACH=armhf\nendif\n'
                        'ifeq ($(CC_MACH),armv7a)\n'
                        'CC_MACH=armhf\nendif\n')
    # The NDK cross-compiler rejects upstream's GCC-only -mfpu and -marm.
    make = replace_once(make, "override CFLAGS+=-mfloat-abi=hard -march=armv6zk -marm -mfpu=vfp -mno-unaligned-access -mtp=cp15 -mcpu=arm1176jzf-s",
                        "override CFLAGS+=-march=armv7-a")
    make = replace_once(make, "override CXXFLAGS+=-mfloat-abi=hard -march=armv6zk -marm -mfpu=vfp -fexceptions -mno-unaligned-access -mtp=cp15 -mcpu=arm1176jzf-s",
                        "override CXXFLAGS+=-march=armv7-a -fexceptions")
    # Link the per-ABI bundled libraries prepared by the workflow. Don't add
    # them to ONE_OBJS as well, or their symbols will be defined twice.
    make = replace_once(make, "$(CORE_OBJS) $(ONE_OBJS) one.o $(LDLIBS)\n",
                        "$(CORE_OBJS) $(ONE_OBJS) one.o $(EXTRA_DEPS) $(LDLIBS)\n")
    if target == "ndk":
        make = replace_once(make, "\tONE_OBJS+=ext/miniupnpc/connecthostport.o ext/miniupnpc/igd_desc_parse.o ext/miniupnpc/minisoap.o ext/miniupnpc/minissdpc.o ext/miniupnpc/miniupnpc.o ext/miniupnpc/miniwget.o ext/miniupnpc/minixml.o ext/miniupnpc/portlistingparse.o ext/miniupnpc/receivedata.o ext/miniupnpc/upnpcommands.o ext/miniupnpc/upnpdev.o ext/miniupnpc/upnperrors.o ext/miniupnpc/upnpreplyparse.o\n", "")
        make = replace_once(make, "\tONE_OBJS+=ext/libnatpmp/natpmp.o ext/libnatpmp/getgateway.o\n", "")
    else:
        # GCC cross-links against the host toolchain. Build target OpenSSL
        # through openssl-sys so no target-side libssl-dev is required.
        manifest = read("rustybits/zeroidc/Cargo.toml")
        manifest = replace_once(manifest, 'thiserror = "1"\n',
                                'thiserror = "1"\nopenssl-sys = { version = "=0.9.116", features = ["vendored"] }\n')
        write("rustybits/zeroidc/Cargo.toml", manifest)
        make = read("make-linux.mk")
        make = replace_once(make, "LDLIBS+=rustybits/target/release/libzeroidc.a -ldl -lssl -lcrypto\n",
                            "LDLIBS+=rustybits/target/aarch64-unknown-linux-gnu/release/libzeroidc.a -ldl\n")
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
