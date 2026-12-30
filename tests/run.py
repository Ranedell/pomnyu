import os,subprocess
from pathlib import Path
from zipfile import ZipFile
os.chdir(Path(__file__).resolve().parents[1])
deps=Path(".deps/robo")
store="--rustore" in __import__("sys").argv
out=Path("build/store-tests" if store else "build/robo")
apk="RuStore/1.6.0/Pomnyu-1.6.0.apk" if store else "Pomnyu.apk"
asr="--asr-test" in __import__("sys").argv
if asr: apk="SpeechTest/Pomnyu-Test-1.6.0.apk"
if "--cloud-preview" in __import__("sys").argv:
    if store: raise ValueError("Choose only one variant")
    apk="CloudTest/Pomnyu-1.1.0-beta.3.apk" if Path("app/yandex-android.id").is_file() else "CloudTest/Pomnyu-1.1.0-beta.2.apk"
if "--sdk-test" in __import__("sys").argv:
    apk="build/sdk-test.apk"
(out/"com/android/tools/test_config.properties").parent.mkdir(exist_ok=True,parents=True)
jdk=Path(os.environ.get("JAVA_HOME","C:/Program Files/Android/Android Studio/jbr"))
os.environ["PATH"]=str(jdk/"bin")+os.pathsep+os.environ["PATH"]
libs=Path("app/build/test-libraries")
for aar in [*deps.glob("*.aar"), *libs.glob("*.aar")]:
    with ZipFile(aar) as z:
        aar.with_suffix(".jar").write_bytes(z.read("classes.jar"))
(out/"com/android/tools/test_config.properties").write_text(f"""android_resource_apk={apk}
android_merged_manifest=app/build/intermediates/merged_manifests/release/processReleaseManifest/AndroidManifest.xml
android_merged_resources=app/src/main/res
android_merged_assets=app/src/main/assets
android_custom_package=ru.pomnyu.local
""")
inter=Path("app/build/intermediates")
cp=os.pathsep.join([str(out),str(inter/"javac/release/compileReleaseJavaWithJavac/classes"),
    str(inter/"compile_and_runtime_not_namespaced_r_class_jar/release/processReleaseResources/R.jar"),
    str(deps/"*"),str(libs/"*")])
sdk=Path(os.environ.get("ANDROID_HOME",Path.home()/"AppData/Local/Android/Sdk"))
classes=["AndroidTest","SyncTest"]
if asr: classes=['SpeechTest']
elif store: classes.append('SpeechTest')
elif not store: classes.append("ConnectedTest")
if store or apk.endswith(("sdk-test.apk","beta.3.apk")): classes.append("YandexLoginTest")
if store and Path("tests/StoreTest.java").exists(): classes.append("StoreTest")
subprocess.run(["javac","-encoding","UTF-8","-cp",str(sdk/"platforms/android-34/android.jar")+os.pathsep+cp,"-d",out,*["tests/"+x+".java" for x in classes]],check=True)
subprocess.run(["java","--add-opens=java.base/java.io=ALL-UNNAMED","-Drobolectric.offline=true","-Drobolectric.dependency.dir="+str(deps),"-cp",cp,
                "org.junit.runner.JUnitCore",*["ru.pomnyu.local."+x for x in classes]],check=True)
