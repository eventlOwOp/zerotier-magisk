"""Prepare ZeroTierOne 1.16.2 for the module's Android NDK build."""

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


make = read("make-linux.mk")
# Upstream builds both Rust crates even with SSO disabled. The GCC build
# keeps SSO and uses its own Rust link step; NDK compiles without Rust.
make = replace_once(make, "ifeq ($(ZT_SSO_SUPPORTED), 1)\nifeq ($(ZT_EMBEDDED),)\nzeroidc:",
                     "ifeq ($(filter android,$(shell $(CC) -dumpmachine)),)\nifeq ($(ZT_SSO_SUPPORTED), 1)\nifeq ($(ZT_EMBEDDED),)\nzeroidc:")
make = replace_once(make, "endif\n\nifeq ($(ZT_CONTROLLER), 1)\nsmeeclient:",
                     "endif\nendif\n\nifeq ($(ZT_CONTROLLER), 1)\nsmeeclient:")
make = replace_once(make, "$(ONE_OBJS): zeroidc smeeclient\n", "")
# The module embeds libc++ so the binary does not depend on a copied shared
# runtime or on the platform's C++ library via LD_LIBRARY_PATH.
make = replace_once(make, "LDLIBS?=\n", "LDLIBS?=\nLDFLAGS+=-static-libstdc++\n")
# NDK's dumpmachine uses armv7a-..., not the armhf tag upstream recognizes.
make = replace_once(make, "CC_MACH=$(shell $(CC) -dumpmachine | cut -d '-' -f 1)\n",
                     'CC_MACH=$(shell $(CC) -dumpmachine | cut -d "-" -f 1)\n'
                     'ifeq ($(shell $(CC) -dumpmachine | cut -d "-" -f 3 | cut -d "." -f 1),android)\n'
                     'CC_MACH=armhf\nendif\n')
# Link the per-ABI bundled libraries prepared by the workflow. Don't add
# them to ONE_OBJS as well, or their symbols will be defined twice.
make = replace_once(make, "$(CORE_OBJS) $(ONE_OBJS) one.o $(LDLIBS)\n",
                     "$(CORE_OBJS) $(ONE_OBJS) one.o $(EXTRA_DEPS) $(LDLIBS)\n")
make = replace_once(make, "\tONE_OBJS+=ext/miniupnpc/connecthostport.o ext/miniupnpc/igd_desc_parse.o ext/miniupnpc/minisoap.o ext/miniupnpc/minissdpc.o ext/miniupnpc/miniupnpc.o ext/miniupnpc/miniwget.o ext/miniupnpc/minixml.o ext/miniupnpc/portlistingparse.o ext/miniupnpc/receivedata.o ext/miniupnpc/upnpcommands.o ext/miniupnpc/upnpdev.o ext/miniupnpc/upnperrors.o ext/miniupnpc/upnpreplyparse.o\n", "")
make = replace_once(make, "\tONE_OBJS+=ext/libnatpmp/natpmp.o ext/libnatpmp/getgateway.o\n", "")
write("make-linux.mk", make)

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
