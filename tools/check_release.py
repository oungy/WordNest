"""Check the universal APK in CI and optionally verify the official release signature."""

import argparse
from hashlib import sha256
import os
from pathlib import Path
import re
import subprocess
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
PACKAGE = "io.github.oungy.wordnest.android"
CERT_SHA256 = "40b055a1ce065fa23dc4dd91e3c22beffb3f0c4f3ab04d2598c02b4bf7d05c1c"
ABIS = {"arm64-v8a", "armeabi-v7a", "x86", "x86_64"}
WORDBOOKS = {"lookup.tsv"} | {f"atlas-{level}.tsv" for level in ("A1", "A2", "B1", "B2", "C1", "C2")}


def check(ok, message):
    if not ok:
        raise SystemExit(message)


def sdk_tool(name, *args):
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    check(sdk, "Set ANDROID_HOME to your Android SDK directory.")
    tools = Path(sdk) / "build-tools/35.0.0"
    if name == "apksigner":
        command = ["java", "-jar", str(tools / "lib/apksigner.jar")]
    else:
        command = [str(tools / (name + (".exe" if os.name == "nt" else "")))]
    return subprocess.check_output(command + list(args), encoding="utf-8", errors="replace")


def check_archive(apk):
    with ZipFile(apk) as archive:
        names = archive.namelist()
        check(len(set(names)) == len(names) and archive.testzip() is None, "Malformed APK")
        libs = {key.split("/")[1] for key in names if key.startswith("lib/") and key.endswith(".so")}
        check(libs == ABIS, f"Unexpected ABIs: {libs}")
        check(archive.read("assets/dexopt/baseline.prof"), "Missing Baseline Profile")
        directory = "assets/wordpacks/"
        bundled = {name[len(directory):] for name in names if name.startswith(directory) and not name.endswith("/")}
        check(bundled == WORDBOOKS, f"Unexpected wordbook assets (missing or extra): {sorted(bundled ^ WORDBOOKS)}")
        for doc in ("LICENSE", "NOTICE.md"):
            check(archive.read("assets/legal/" + doc) == (ROOT / doc).read_bytes(), f"Stale {doc}")
        for name in WORDBOOKS:
            book = ROOT / "app/src/main/assets/wordpacks" / name
            check(archive.read(directory + name) == book.read_bytes(), f"Stale wordbook: {name}")
        for name in names:
            check(not name.lower().endswith((".keystore", ".p12", ".jks", ".dpapi", ".pem", ".db")),
                  f"Private file in APK: {name}")
            if name.endswith(".dex"):
                data = archive.read(name)
                for marker in (b"LoopbackHttpsTest", b"TutorJourneyTest", b"fixture-secret-example",
                               b"wordnest.test.ui", b"ui-fixture", b"fixture-campus", b"fixture-foundations",
                               b"fixture-everyday"):
                    check(marker not in data, "Test data found in APK")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    parser.add_argument("--official", action="store_true", help="require the official certificate and filename")
    args = parser.parse_args()
    apk = args.apk.resolve()
    check_archive(apk)
    info = sdk_tool("aapt", "dump", "badging", str(apk))
    check(f"package: name='{PACKAGE}' " in info, "Unexpected application ID")
    check("application-debuggable" not in info and "testOnly" not in info, "Development build")
    check("sdkVersion:'26'" in info and "targetSdkVersion:'36'" in info, "Check supported Android versions")
    version = re.search(r"versionName='(\d+\.\d+\.\d+)'", info)
    check(version, "A stable x.y.z version is required.")
    gradle = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
    expected_code = re.search(r"^\s*versionCode\s*=\s*(\d+)\s*$", gradle, re.MULTILINE)
    expected_name = re.search(r'^\s*versionName\s*=\s*"([^"]+)"\s*$', gradle, re.MULTILINE)
    check(expected_code and f"versionCode='{expected_code[1]}'" in info, "Version code differs from build.gradle.kts")
    check(expected_name and expected_name[1] == version[1], "Version name differs from build.gradle.kts")
    sdk_tool("zipalign", "-c", "-P", "16", "4", str(apk))
    if args.official:
        expected = f"WordNest-{version[1]}-android-universal.apk"
        check(apk.name == expected, f"Expected {expected}")
        signer = sdk_tool("apksigner", "verify", "--verbose", "--print-certs", str(apk))
        certs = re.findall(r"Signer #\d+ certificate SHA-256 digest: (\w+)", signer)
        check(certs == [CERT_SHA256], "Unexpected release signer")
        print(f"Signer SHA-256: {CERT_SHA256}")
    print(info.splitlines()[0])
    print("Universal APK verified:", ", ".join(sorted(ABIS)))
    print(sha256(apk.read_bytes()).hexdigest(), " " + apk.name)


if __name__ == "__main__":
    main()
