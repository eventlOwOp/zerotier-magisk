#!/usr/bin/env python3
"""Package a built ZeroTier binary with the Magisk scripts and source metadata."""

from __future__ import annotations

import argparse
import hashlib
import shutil
import tempfile
import zipfile
from pathlib import Path


def main() -> None:
    repo = Path(__file__).resolve().parent.parent
    parser = argparse.ArgumentParser()
    parser.add_argument("--channel", choices=("stable", "nightly"), required=True)
    parser.add_argument("--upstream-version", required=True)
    parser.add_argument("--source-ref", required=True)
    parser.add_argument("--source-commit", required=True)
    parser.add_argument("--build-date", required=True, help="UTC build date, YYYYMMDD")
    parser.add_argument("--module-commit", required=True)
    parser.add_argument("--toolchain", choices=("ndk", "gcc"), required=True)
    parser.add_argument("--arch", choices=("aarch64", "arm"), required=True)
    parser.add_argument("--variant", choices=("default", "sso"), default="default")
    parser.add_argument("--binary", type=Path, required=True)
    parser.add_argument("--module-dir", type=Path, default=repo / "magisk")
    parser.add_argument("--output-dir", type=Path, default=repo.parent / "dist")
    args = parser.parse_args()

    if args.variant == "sso" and (args.toolchain != "gcc" or args.arch != "aarch64"):
        parser.error("the SSO variant is only supported for AArch64 GCC")
    if not args.binary.is_file():
        parser.error(f"missing ZeroTier binary: {args.binary}")
    if len(args.build_date) != 8 or not args.build_date.isdigit():
        parser.error("build date must be eight digits, YYYYMMDD")

    version = args.upstream_version.removeprefix("v")
    short = args.source_commit[:7]
    if args.channel == "stable":
        label = f"v{version}"
        module_version = label
        description = f"ZeroTier {version} release, {args.toolchain.upper()} {args.arch}"
        source_url = f"https://github.com/zerotier/ZeroTierOne/archive/{args.source_commit}.tar.gz"
    else:
        label = f"nightly-{args.build_date}-{short}"
        module_version = f"v{version}-nightly.{args.build_date}.{short}"
        description = f"ZeroTier nightly {args.build_date} {short}, upstream {args.source_ref}, {args.toolchain.upper()} {args.arch}"
        source_url = f"https://github.com/zerotier/ZeroTierOne/commit/{args.source_commit}"

    filename = f"zerotier-magisk-{label}-{args.arch}-{args.toolchain}"
    if args.variant == "sso":
        filename += "-sso"
    args.output_dir.mkdir(parents=True, exist_ok=True)
    output = args.output_dir / (filename + ".zip")

    with tempfile.TemporaryDirectory(prefix="zerotier-module-") as temp:
        staging = Path(temp)
        shutil.copytree(args.module_dir, staging, dirs_exist_ok=True)
        binary = staging / "zerotier" / "zerotier-one"
        shutil.copyfile(args.binary, binary)
        binary.chmod(0o755)

        prop = staging / "module.prop"
        lines = prop.read_text(encoding="utf-8").splitlines()
        updated = []
        for line in lines:
            if line.startswith("version="):
                line = "version=" + module_version
            elif line.startswith("description="):
                line = "description=" + description
            updated.append(line)
        prop.write_text("\n".join(updated) + "\n", encoding="utf-8")

        (staging / "source.txt").write_text(
            "\n".join(
                (
                    f"channel={args.channel}",
                    f"upstream_repository=https://github.com/zerotier/ZeroTierOne",
                    f"upstream_version={version}",
                    f"upstream_ref={args.source_ref}",
                    f"upstream_commit={args.source_commit}",
                    f"upstream_source={source_url}",
                    f"module_repository=https://github.com/eventlOwOp/zerotier-magisk",
                    f"module_commit={args.module_commit}",
                    f"build_date_utc={args.build_date}",
                    f"toolchain={args.toolchain}",
                    f"arch={args.arch}",
                    f"variant={args.variant}",
                    "",
                )
            ),
            encoding="utf-8",
        )

        with zipfile.ZipFile(output, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as archive:
            for path in sorted(staging.rglob("*")):
                if path.is_file():
                    archive.write(path, path.relative_to(staging).as_posix())

    digest = hashlib.sha256(output.read_bytes()).hexdigest()
    print(f"{output.name}  {digest}")


if __name__ == "__main__":
    main()
