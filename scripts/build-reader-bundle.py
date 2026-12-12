#!/usr/bin/env python3
"""Build the Reader patch source on top of its pinned Morphe release."""

import argparse
import hashlib
import os
from pathlib import Path
import subprocess
import tempfile
import zipfile


ROOT = Path(__file__).resolve().parents[1]
BASE_HASH = "36f397dcc3df2803ecfc3004e50cf5dce3d52fae96bc85db3dbcac92febf1bc9"
PATCH_SOURCE = ROOT / "patches/src/main/kotlin/net/holcroft/morphe/reddit/reader"
PATCH_INDEX = "META-INF/morphe/patch-classes"
MANIFEST = "META-INF/MANIFEST.MF"


def run(*arguments):
    subprocess.run([str(argument) for argument in arguments], check=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", type=Path, required=True, help="Official Morphe 2.6.0-dev.10 MPP")
    parser.add_argument("--cli", type=Path, required=True, help="Morphe Desktop 2.7.0 JAR")
    parser.add_argument("--java-home", type=Path, required=True, help="JDK 21 directory")
    parser.add_argument("--compiler-lib", type=Path, required=True, help="Gradle 9.8.2 lib directory")
    parser.add_argument("--android-sdk", type=Path, required=True, help="Android SDK with platform and build-tools 36")
    parser.add_argument("--out", type=Path, required=True, help="Output .mpp")
    args = parser.parse_args()

    args.base = args.base.resolve()
    args.cli = args.cli.resolve()
    if args.out.resolve() in (args.base, args.cli):
        parser.error("Choose an output path separate from the original bundle and CLI.")
    if hashlib.sha256(args.base.read_bytes()).hexdigest() != BASE_HASH:
        parser.error("The base must match the official Morphe 2.6.0-dev.10 bundle.")

    executable = ".exe" if os.name == "nt" else ""
    java = args.java_home / "bin" / f"java{executable}"
    d8 = args.android_sdk / "build-tools/36.0.0/lib/d8.jar"
    android = args.android_sdk / "platforms/android-36/android.jar"
    args.out.parent.mkdir(parents=True, exist_ok=True)

    with tempfile.TemporaryDirectory(prefix="reddit-reader-") as temp, zipfile.ZipFile(args.base) as upstream:
        work = Path(temp)
        # Give both JVM and DEX loaders the custom entry points and their upstream dependencies.
        compile_base = work / "upstream.jar"
        compile_base.write_bytes(args.base.read_bytes())
        classes = work / "classes"
        run(
            java, "-cp", args.compiler_lib / "*", "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler",
            "-no-stdlib", "-no-reflect", "-jvm-target", "17", "-module-name", "reddit_reader",
            "-classpath", os.pathsep.join((str(compile_base), str(args.cli))),
            f"-Xfriend-paths={compile_base}", "-d", classes,
            *sorted(PATCH_SOURCE.glob("*.kt")),
        )

        patch_jar = work / "reader.jar"
        patch_files = {p.relative_to(classes).as_posix(): p for p in sorted(classes.rglob("*")) if p.is_file()}
        with zipfile.ZipFile(patch_jar, "w", zipfile.ZIP_DEFLATED) as jar:
            for entry, path in patch_files.items():
                jar.write(path, entry)

        upstream_dex = work / "upstream.dex"
        upstream_dex.write_bytes(upstream.read("classes.dex"))
        compiled_dex = work / "compiled.zip"
        run(java, "-cp", d8, "com.android.tools.r8.D8", "--min-api", "26",
            "--lib", android, "--output", compiled_dex, upstream_dex, patch_jar)

        with zipfile.ZipFile(compiled_dex) as compiled:
            if compiled.namelist() != ["classes.dex"]:
                raise ValueError("The Morphe Android bundle requires one patch DEX.")
            dex = compiled.read("classes.dex")

        manifest = upstream.read(MANIFEST).decode().replace(
            "Name: Morphe Patches", "Name: Reddit Reader for Morphe",
        ).replace(
            "Description: Patches for Morphe", "Description: A compact reading experience for the Reddit app",
        ).replace(
            "Version: 2.6.0-dev.10", "Version: 0.1.0",
        )
        index = "\n".join((
            "version=1",
            "max-class-file-version=61",
            "net.holcroft.morphe.reddit.reader.RedditReaderPatchKt",
            "",
        )).encode()
        replacements = {MANIFEST: manifest.encode(), PATCH_INDEX: index, "classes.dex": dex}
        if patch_files.keys() & set(upstream.namelist()):
            raise ValueError("A Reader class shadows a class in the original bundle.")

        bundle_path = work / "reader.mpp"
        with zipfile.ZipFile(bundle_path, "w", zipfile.ZIP_DEFLATED) as bundle:
            for entry in upstream.infolist():
                bundle.writestr(entry, replacements.get(entry.filename, upstream.read(entry)))
            for entry, path in patch_files.items():
                bundle.write(path, entry)
            for entry in ("LICENSE", "NOTICE"):
                if f"META-INF/{entry}" not in upstream.namelist():
                    bundle.write(ROOT / entry, f"META-INF/{entry}")
        args.out.write_bytes(bundle_path.read_bytes())

    print(f"Built {args.out}")


if __name__ == "__main__":
    main()
