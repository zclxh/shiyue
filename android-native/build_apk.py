#!/usr/bin/env python3
"""Build the native 拾页 Android app without Gradle.

Requirements: JDK 17+ and an Android SDK with build-tools 34+ and a platform.
The shipped APK contains no HTML and no WebView: only Java, resources, and a
JSON reading library.
"""
from __future__ import annotations

import argparse
import hashlib
import os
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path

try:
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    sys.stderr.reconfigure(encoding="utf-8", errors="replace")
except Exception:
    pass

os.environ.setdefault("JAVA_TOOL_OPTIONS", "-Duser.language=en -Duser.country=US")

ANDROID = Path(__file__).resolve().parent
ROOT = ANDROID.parent
WORKSPACE = ROOT.parent
SDK = Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ.get("ANDROID_HOME")
           or (WORKSPACE / ".tools" / "android-sdk"))

BUILD_TOOL_DIRS = sorted(
    [path for path in (SDK / "build-tools").glob("*") if (path / "aapt2.exe").exists()],
    key=lambda path: tuple(int(part) if part.isdigit() else 0 for part in path.name.split(".")),
    reverse=True,
)
BUILD_TOOLS = BUILD_TOOL_DIRS[0] if BUILD_TOOL_DIRS else SDK / "build-tools" / "36.0.0"
PLATFORM_DIRS = sorted(
    [path for path in (SDK / "platforms").glob("android-*") if (path / "android.jar").exists()],
    key=lambda path: int(path.name.split("-")[-1]) if path.name.split("-")[-1].isdigit() else 0,
    reverse=True,
)
PLATFORM = PLATFORM_DIRS[0] if PLATFORM_DIRS else SDK / "platforms" / "android-36"
ANDROID_JAR = PLATFORM / "android.jar"
BUILD = ANDROID / "build"
DIST = ANDROID / "dist"
VERSION_CODE = 10
VERSION_NAME = "2.6.0"
APK_NAME = f"Shiyue-{VERSION_NAME}.apk"

JDK_CANDIDATES = []
if os.environ.get("JAVA_HOME"):
    JDK_CANDIDATES.append(Path(os.environ["JAVA_HOME"]))
JDK_CANDIDATES.extend(sorted((WORKSPACE / ".tools" / "jdk21").glob("jdk-*")))
JAVA_HOME = next((path for path in JDK_CANDIDATES if (path / "bin" / "java.exe").exists()), None)
JAVA = JAVA_HOME / "bin" / "java.exe" if JAVA_HOME else None
JAVAC = JAVA_HOME / "bin" / "javac.exe" if JAVA_HOME else None
JAR = JAVA_HOME / "bin" / "jar.exe" if JAVA_HOME else None
KEYTOOL = JAVA_HOME / "bin" / "keytool.exe" if JAVA_HOME else None
AAPT2 = BUILD_TOOLS / "aapt2.exe"
ZIPALIGN = BUILD_TOOLS / "zipalign.exe"
APKSIGNER = BUILD_TOOLS / "apksigner.bat"
D8 = BUILD_TOOLS / "d8.bat"


def log(message: str) -> None:
    print(f"\n==> {message}", flush=True)


def run(command: list[str], *, cwd: Path = ANDROID, env: dict | None = None, check: bool = True) -> subprocess.CompletedProcess:
    command = [str(part) for part in command]
    print("    " + " ".join(command), flush=True)
    actual = command
    if command and command[0].lower().endswith((".bat", ".cmd")):
        actual = ["cmd.exe", "/c", *command]
    result = subprocess.run(
        actual,
        cwd=str(cwd),
        env=env or os.environ.copy(),
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        text=True,
        encoding="utf-8",
        errors="replace",
    )
    if result.stdout:
        for line in result.stdout.strip().splitlines():
            if line.strip():
                print("    " + line, flush=True)
    if check and result.returncode != 0:
        raise SystemExit(f"Command failed ({result.returncode}): {command}")
    return result


def validate_native_only() -> None:
    forbidden_suffixes = {".html", ".htm", ".css", ".js", ".mjs", ".webmanifest"}
    offenders = [path for path in (ANDROID / "assets").rglob("*")
                 if path.is_file() and path.suffix.lower() in forbidden_suffixes]
    if offenders:
        raise SystemExit("Native build contains web assets: " + ", ".join(map(str, offenders)))
    java_text = "\n".join(path.read_text(encoding="utf-8") for path in (ANDROID / "java").rglob("*.java"))
    if "import android.webkit" in java_text or "extends WebView" in java_text or "new WebView" in java_text:
        raise SystemExit("Native build must not depend on WebView.")


def build_resources() -> Path:
    log("编译原生资源")
    if BUILD.exists():
        shutil.rmtree(BUILD)
    (BUILD / "classes").mkdir(parents=True, exist_ok=True)
    (BUILD / "dex").mkdir(parents=True, exist_ok=True)
    compiled = BUILD / "compiled"
    compiled.mkdir(parents=True, exist_ok=True)
    run([AAPT2, "compile", "--dir", str(ANDROID / "res"), "-o", str(compiled)])
    if not any(compiled.rglob("*.flat")):
        raise SystemExit("aapt2 produced no resources")
    return compiled


def run_aapt_link(compiled: Path) -> Path:
    log("链接 APK（manifest / resources / assets）")
    unsigned = BUILD / "unsigned.apk"
    flat_files = sorted(str(path) for path in compiled.rglob("*.flat"))
    run([AAPT2, "link", "-o", str(unsigned), "-I", str(ANDROID_JAR),
         "--manifest", str(ANDROID / "AndroidManifest.xml"),
         "--auto-add-overlay", "--min-sdk-version", "26", "--target-sdk-version", "34",
         "--version-code", str(VERSION_CODE), "--version-name", VERSION_NAME,
         "-A", str(ANDROID / "assets"), *flat_files])
    return unsigned


def compile_java() -> Path:
    log("编译原生 Java")
    classes = BUILD / "classes"
    sources = sorted((ANDROID / "java").rglob("*.java"))
    env = os.environ.copy()
    env["JAVA_HOME"] = str(JAVA_HOME)
    run([JAVAC, "-encoding", "UTF-8", "-source", "8", "-target", "8",
         "-classpath", str(ANDROID_JAR), "-d", str(classes),
         *[str(source) for source in sources]], env=env)
    return classes


def dex_classes(classes: Path) -> Path:
    log("D8 生成 classes.dex")
    output = BUILD / "dex"
    # Pass one jar instead of every class path: Windows has a ~32 KB command line.
    classes_jar = BUILD / "classes.jar"
    if classes_jar.exists():
        classes_jar.unlink()
    env = os.environ.copy()
    env["JAVA_HOME"] = str(JAVA_HOME)
    run([JAR, "--create", "--file", str(classes_jar), "-C", str(classes), "."], env=env)
    run([D8, "--lib", str(ANDROID_JAR), "--min-api", "26", "--output", str(output),
         str(classes_jar)], env=env)
    dex = output / "classes.dex"
    if not dex.exists():
        raise SystemExit("D8 did not produce classes.dex")
    return dex


def add_dex(apk: Path, dex: Path) -> None:
    log("写入 classes.dex")
    with zipfile.ZipFile(apk, "a", compression=zipfile.ZIP_DEFLATED) as archive:
        archive.write(dex, "classes.dex")


def keystore() -> Path:
    folder = ANDROID / "keystore"
    folder.mkdir(parents=True, exist_ok=True)
    path = folder / "shiyue-release.jks"
    if path.exists():
        return path
    legacy = ROOT / "android" / "keystore" / "shiyue-release.jks"
    if legacy.exists():
        shutil.copy2(legacy, path)
        return path
    log("生成本地签名密钥")
    run([KEYTOOL, "-genkeypair", "-v", "-keystore", str(path),
         "-storepass", "shiyue123", "-alias", "shiyue", "-keypass", "shiyue123",
         "-keyalg", "RSA", "-keysize", "2048", "-validity", "10000",
         "-dname", "CN=Shiyue Reader, OU=App, O=Shiyue, L=Shanghai, ST=Shanghai, C=CN",
         "-noprompt"], env={**os.environ, "JAVA_HOME": str(JAVA_HOME)})
    return path


def sign_apk(unsigned: Path, keystore_path: Path) -> Path:
    log("对齐并签名 APK")
    aligned = BUILD / "aligned.apk"
    run([ZIPALIGN, "-f", "-p", "4", str(unsigned), str(aligned)])
    DIST.mkdir(parents=True, exist_ok=True)
    output = DIST / APK_NAME
    if output.exists():
        output.unlink()
    env = {**os.environ, "JAVA_HOME": str(JAVA_HOME)}
    run([APKSIGNER, "sign", "--ks", str(keystore_path), "--ks-key-alias", "shiyue",
         "--ks-pass", "pass:shiyue123", "--key-pass", "pass:shiyue123",
         "--out", str(output), str(aligned)], env=env)
    verify = run([APKSIGNER, "verify", "--verbose", "--print-certs", str(output)], env=env, check=False)
    if verify.returncode != 0:
        raise SystemExit("APK signature verification failed")
    return output


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--keystore", default=None)
    args = parser.parse_args()

    if not JAVA or not JAVA.exists():
        raise SystemExit(f"JDK not found under {JAVA_HOME}")
    for required in [ANDROID_JAR, AAPT2, ZIPALIGN, APKSIGNER, D8]:
        if not Path(required).exists():
            raise SystemExit(f"Missing build dependency: {required}")

    validate_native_only()
    compiled = build_resources()
    unsigned = run_aapt_link(compiled)
    classes = compile_java()
    dex = dex_classes(classes)
    add_dex(unsigned, dex)
    keystore_path = Path(args.keystore).resolve() if args.keystore else keystore()
    apk = sign_apk(unsigned, keystore_path)

    digest = hashlib.sha256(apk.read_bytes()).hexdigest()
    print(f"\nAPK: {apk}")
    print(f"Size: {apk.stat().st_size / 1024:.1f} KB")
    print(f"SHA-256: {digest}")
    print("Install: adb install -r " + str(apk))


if __name__ == "__main__":
    main()
