"""Prepare standalone APKs and a SHA-256 manifest. No network publication."""
from hashlib import sha256
from pathlib import Path
import re
import shutil
import subprocess
from zipfile import ZipFile

ABIS = ("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
CERT = "dfcd139c8b4d4665b7576658a440e846f578971f8b88c62e8c4a991441ef395c"


def inspect(apk, tools, abis):
    signature = subprocess.check_output(["java", "-jar", tools/"lib/apksigner.jar",
        "verify", "--print-certs", apk], encoding="utf-8", errors="replace")
    if "certificate SHA-256 digest: " + CERT not in signature:
        raise ValueError(f"Unexpected certificate in {apk}")
    info = subprocess.check_output([tools/"aapt.exe", "dump", "badging", apk]).decode()
    if "name='ru.pomnyu.reminders' versionCode='23' versionName='1.6.2'" not in info or "application-debuggable" in info:
        raise ValueError(f"Unexpected app in {apk}")
    expected = {f"lib/{abi}/lib{name}.so" for abi in abis for name in ("vosk", "jnidispatch")}
    tiny = "arm64-v8a" in abis
    resources = subprocess.check_output([tools/"aapt.exe", "dump", "--values", "resources", apk]).decode()
    flags = re.findall(r":bool/tiny_bundled:[^\n]*\n\s*\(boolean\) (true|false)", resources)
    if flags != [str(tiny).lower()]:
        raise ValueError(f"Incorrect TinyASR setting in {apk}")
    if tiny:
        expected.add("lib/arm64-v8a/libtinyasr.so")
    with ZipFile(apk) as z:
        names = set(z.namelist())
        if expected != {n for n in names if n.startswith("lib/")} or z.testzip():
            raise ValueError(f"Invalid libraries or archive in {apk}")
        for n in ["assets/en-ru-uk.tzf.pack", "assets/silero_vad.onnx.pack"]:
            if (n in names) != tiny:
                raise ValueError(f"Unexpected speech model set in {apk}")
        shared = {"assets/ru.zip", "assets/privacy.txt", "assets/NOTICE.txt",
                  "assets/NOTICE-YANDEX.txt", "assets/LICENSE.txt", "AndroidManifest.xml"}
        shared.update(n for n in names if n.endswith(".dex"))
        shared.update(expected)
        if tiny:
            shared.update(n for n in names if n.endswith(".pack"))
            shared.update(["assets/Apache-TinyASR.txt","assets/SILERO-LICENSE.txt"])
        hashes = {n: sha256(z.read(n)).digest() for n in shared}
    return hashes, set(re.findall(r"uses-permission[^:]*: name='([^']+)'", info))


def prepare(universal, built, tools, assemble):
    folder = Path("build/github") / universal.parent.name
    folder.mkdir(exist_ok=True, parents=True)
    original, permissions = inspect(universal, tools, ABIS)
    files = [folder / f"{universal.stem}-universal.apk"]
    shutil.copyfile(universal, files[0])
    for abi in ABIS:
        assemble(abi)
        parts, requested = inspect(built, tools, [abi])
        diff = [n for n, digest in parts.items() if original.get(n) != digest]
        if diff or permissions != requested:
            raise ValueError(f"Unexpected changes in {abi}: {diff}")
        dest = folder / f"{universal.stem}-{abi}.apk"
        shutil.copyfile(built, dest)
        files.append(dest)
    hashes = "".join(f"{sha256(f.read_bytes()).hexdigest()}  {f.name}\n" for f in files)
    (folder/"SHA256SUMS.txt").write_text(hashes, encoding="ascii", newline="\n")
    print(hashes)
