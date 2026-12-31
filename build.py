"""Build the Android package with SDK tools, JDK 17 and Python 3.10+."""
import hashlib
import os
from pathlib import Path
import subprocess
import sys
import urllib.request
import shutil

ROOT = Path(__file__).resolve().parent
os.chdir(ROOT)
sdk = Path(os.getenv("ANDROID_HOME") or os.getenv("ANDROID_SDK_ROOT") or Path.home() / "AppData/Local/Android/Sdk")
jdk = Path(os.getenv("JAVA_HOME") or "C:/Program Files/Android/Android Studio/jbr")
tools = sdk / "build-tools/35.0.0"
android = sdk / "platforms/android-34/android.jar"
src = Path("app/src/main")
deps = Path(".deps")
out = Path("build")
for d in (deps, out):
    d.mkdir(exist_ok=True)
os.environ["JAVA_HOME"] = str(jdk)
os.environ["PATH"] = str(jdk/"bin")+os.pathsep+os.environ["PATH"]

def run(*args):
    subprocess.run([str(a) for a in args], check=True)

def download(name,url,sha):
    path = deps/name
    if not path.exists():
        print("Downloading",url,flush=True)
        urllib.request.urlretrieve(url,path)
    if hashlib.sha256(path.read_bytes()).hexdigest() != sha:
        sys.exit(f"SHA256 mismatch: {path}")
    return path

run("javac","-encoding","UTF-8","-d",out/"tests",src/"java/ru/pomnyu/local/When.java","tests/WhenTest.java")
run("java","-cp",out/"tests","ru.pomnyu.local.WhenTest")
if "--test" in sys.argv:
    sys.exit(0)

central="https://repo.maven.apache.org/maven2/"
aars = [
    download("engine.aar",central+"com/alphacephei/vosk-android/0.3.75/vosk-android-0.3.75.aar",
             "ab2f8b91ac8051561aa325546b35fed9a68b36b8121bac5c6fb927525c4adfad"),
    download("jna.aar",central+"net/java/dev/jna/jna/5.18.1/jna-5.18.1.aar",
             "7f053e3ec99e14dd71259c82c1c8a02738d64a13c31226b2acc170f3060951e0")]
model=download("ru.zip","https://alphacephei.com/vosk/models/vosk-model-small-ru-0.22.zip",
               "961d5ff98a17f4aa6de69864d0aa71fa5bac682301d2b5d17a3f24c5c99a46d4")
asr="--asr-test" in sys.argv
store="--rustore" in sys.argv or asr
bundled=store and "--cloud-preview" not in sys.argv and "--sdk-test" not in sys.argv
if bundled:
    for name,sha in [("en-ru-uk.tzf.gz","5215d4e6c90b9c119f1267862d83833ba5b6ea9c28c5df4ebefe4265e26f2f53"),
                     ("silero_vad.onnx.gz","4f4fd094f7d05a852d037c5c190c91fd2c0b87047f4f788da63ad7322e7fbc13")]:
        download("tiny/"+name,"https://raw.githubusercontent.com/dkaraush/tinyasr/c2e03f26442ab2e4b9e14c3919a85eede2f86d84/models/"+name,sha)
    for name in ["Apache-TinyASR.txt","SILERO-LICENSE.txt","lib/arm64-v8a/libtinyasr.so"]:
        if not (deps/"tiny"/name).is_file(): sys.exit("Missing TinyASR dependency: "+name)
preview="--cloud-preview" in sys.argv
sdk_test="--sdk-test" in sys.argv
if sdk_test:
    preview=store=True
if preview and not store:
    sys.exit("Use release.ps1 -CloudPreview for the signed cloud test.")
key=deps/"local-debug.jks"
if (not store or asr) and not key.exists():
    run("keytool","-genkeypair","-keystore",key,"-storepass","android","-keypass","android",
        "-alias","pomnyu","-keyalg","RSA","-keysize","2048","-validity","10000","-dname","CN=Pomnyu Local Debug")

os.environ["ANDROID_HOME"]=str(sdk)
gradle=shutil.which("gradle") or next((Path.home()/".gradle/wrapper/dists").glob("gradle-9.5.1-bin/*/gradle-9.5.1/bin/gradle.bat"),None)
if not gradle:
    sys.exit("Install Gradle 9.5.1 or add it to PATH.")
args=["--offline"] if "--offline" in sys.argv else []
if store:
    if asr:
        args.append("-PasrTest=true")
    elif sdk_test:
        args.append("-PyandexSdkTest=true")
    elif not os.environ.get("POMNYU_STORE_PASSWORD"):
        sys.exit("Use release.ps1 to unlock the RuStore signing key.")
    args.append("-Prustore=true")
    if preview:
        args.append("-PcloudPreview=true")
apk=Path("app/build/outputs/apk/release/app-release.apk")
target=Path("RuStore/1.6.2/Pomnyu-1.6.2.apk") if store else Path("Pomnyu.apk")
if "--github-release" in sys.argv:
    if not bundled or asr:
        sys.exit("GitHub builds require the normal signed release")
    from store.github_release import prepare
    prepare(target, apk, tools, lambda abi: run(gradle,*args,"-PreleaseAbi="+abi,
        ":app:assembleRelease","-x","lintVitalRelease","--console=plain"))
    sys.exit(0)
run(gradle,*args,":app:assembleRelease",":app:testLibraries","-x","lintVitalRelease","--console=plain")
run("java","-jar",tools/"lib/apksigner.jar","verify","--verbose",apk)
if bundled:
    from zipfile import ZipFile
    import gzip
    with ZipFile(apk) as z:
        for name in ["en-ru-uk.tzf","silero_vad.onnx"]:
            data=z.read("assets/"+name+".pack")
            if data!=(deps/"tiny"/(name+".gz")).read_bytes() or not gzip.decompress(data):
                sys.exit("Incorrect speech model: "+name)
        if b"Apache License" not in z.read("assets/Apache-TinyASR.txt") or any("GPL-TinyASR" in n for n in z.namelist()):
            sys.exit("Incorrect speech engine license")
        for name in ["assets/Apache-TinyASR.txt","assets/SILERO-LICENSE.txt","assets/ru.zip","lib/arm64-v8a/libtinyasr.so","lib/arm64-v8a/libvosk.so"]:
            if not z.getinfo(name).file_size: sys.exit("Empty APK entry: "+name)
    manifest=subprocess.check_output([tools/"aapt.exe","dump","badging",apk])
    if asr:
        if b"ru.pomnyu.speechtest" not in manifest or b"android.permission.INTERNET" in manifest:
            sys.exit("Expected isolated offline test APK")
        target=Path("SpeechTest/Pomnyu-Test-1.6.2.apk")
    elif b"name='ru.pomnyu.reminders' versionCode='23' versionName='1.6.2'" not in manifest or b"android.permission.INTERNET" not in manifest:
        sys.exit("Expected main release with cloud support")
elif sdk_test:
    target=out/"sdk-test.apk"
elif preview and Path("app/yandex-android.id").is_file():
    target=Path("CloudTest/Pomnyu-1.1.0-beta.3.apk")
elif preview:
    target=Path("CloudTest/Pomnyu-1.1.0-beta.2.apk")
target.parent.mkdir(exist_ok=True)
shutil.copyfile(apk,target)
print(target.resolve(), target.stat().st_size,"bytes")
