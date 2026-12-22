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
store="--rustore" in sys.argv
preview="--cloud-preview" in sys.argv
sdk_test="--sdk-test" in sys.argv
if sdk_test:
    preview=store=True
if preview and not store:
    sys.exit("Use release.ps1 -CloudPreview for the signed cloud test.")
key=deps/"local-debug.jks"
if not store and not key.exists():
    run("keytool","-genkeypair","-keystore",key,"-storepass","android","-keypass","android",
        "-alias","pomnyu","-keyalg","RSA","-keysize","2048","-validity","10000","-dname","CN=Pomnyu Local Debug")

os.environ["ANDROID_HOME"]=str(sdk)
gradle=shutil.which("gradle") or next((Path.home()/".gradle/wrapper/dists").glob("gradle-9.5.1-bin/*/gradle-9.5.1/bin/gradle.bat"),None)
if not gradle:
    sys.exit("Install Gradle 9.5.1 or add it to PATH.")
args=["--offline"] if "--offline" in sys.argv else []
if store:
    if sdk_test:
        args.append("-PyandexSdkTest=true")
    elif not os.environ.get("POMNYU_STORE_PASSWORD"):
        sys.exit("Use release.ps1 to unlock the RuStore signing key.")
    args.append("-Prustore=true")
    if preview:
        args.append("-PcloudPreview=true")
run(gradle,*args,":app:assembleRelease",":app:testLibraries","-x","lintVitalRelease","--console=plain")
apk=Path("app/build/outputs/apk/release/app-release.apk")
run("java","-jar",tools/"lib/apksigner.jar","verify","--verbose",apk)
target=Path("RuStore/1.2.0/Pomnyu-1.2.0.apk") if store else Path("Pomnyu.apk")
if sdk_test:
    target=out/"sdk-test.apk"
elif preview and Path("app/yandex-android.id").is_file():
    target=Path("CloudTest/Pomnyu-1.1.0-beta.3.apk")
elif preview:
    target=Path("CloudTest/Pomnyu-1.1.0-beta.2.apk")
target.parent.mkdir(exist_ok=True)
shutil.copyfile(apk,target)
print(target.resolve(), target.stat().st_size,"bytes")
