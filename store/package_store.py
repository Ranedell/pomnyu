"""Rebuild the local publishing kit from the signed APK and Android UI tests."""
import hashlib
from html import escape
import os
from pathlib import Path
import re
import struct
import subprocess
from zipfile import ZipFile

src = Path(__file__).resolve().parent
root = src.parent
version = "1.6.0"
out = root / "RuStore" / version
apk = out / f"Pomnyu-{version}.apk"
archive = root / f"Pomnyu-RuStore-{version}.zip"
expected = "dfcd139c8b4d4665b7576658a440e846f578971f8b88c62e8c4a991441ef395c"
sdk = Path(os.getenv("ANDROID_HOME", Path.home() / "AppData/Local/Android/Sdk"))
tools = sdk / "build-tools/35.0.0"
jdk = Path(os.getenv("JAVA_HOME", "C:/Program Files/Android/Android Studio/jbr"))

def require(ok, message):
    if not ok:
        raise ValueError(message)

def read(*cmd):
    return subprocess.check_output(cmd, cwd=out, encoding="utf-8", errors="replace")

signature = read(jdk/"bin/java.exe", "-jar", tools/"lib/apksigner.jar", "verify", "--print-certs", apk)
require("certificate SHA-256 digest: "+expected in signature, "Wrong signing key")
manifest = read(tools/"aapt.exe", "dump", "badging", apk.name)
require(f"name='ru.pomnyu.reminders' versionCode='21' versionName='{version}'" in manifest, "Wrong application")
require("application-debuggable" not in manifest, "Debug build")
permissions = set(re.findall(r"uses-permission[^:]*: name='([^']+)'", manifest))
require(permissions == {"android.permission."+name for name in
    "INTERNET ACCESS_NETWORK_STATE POST_NOTIFICATIONS VIBRATE FOREGROUND_SERVICE FOREGROUND_SERVICE_MEDIA_PLAYBACK WAKE_LOCK RECORD_AUDIO SCHEDULE_EXACT_ALARM RECEIVE_BOOT_COMPLETED".split()} | {"ru.pomnyu.reminders.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"}, "Review permissions")
with ZipFile(apk) as package:
    dex = b"".join(package.read(n) for n in package.namelist() if n.endswith(".dex"))
    for name in ("googleapis.com/drive", "googleapis.com/upload/drive", "Google Диск", "VK ID", "ru.mail.cloud",
                 "com/google/android/gms/auth", "com.google.android.apps.docs", "appDataFolder"):
        require(name.encode() not in dex, "Unexpected integration: "+name)
    require(b"cloud-api.yandex.net" in dex and b"com/yandex/authsdk" in dex, "Missing Yandex integration")
    policy = package.read("assets/privacy.txt").decode("utf-8").replace("\r\n","\n").strip()
    require(policy == (root/"app/src/rustore/assets/privacy.txt").read_text("utf-8").strip(), "Rebuild APK")
    require("assets/NOTICE.txt" in package.namelist() and "assets/LICENSE.txt" in package.namelist(), "Missing licenses")

for source, target in [("01-tasks","01-tasks"),("02-voice","02-voice"),("06-done","06-done"),
                       ("days","07-days"),("move","08-move"),("list","09-list"),("sketch","10-sketch")]:
    (out/"screenshots"/(target+".png")).write_bytes((root/"build"/("test-dark-"+source+".png")).read_bytes())
images = ["icon-512.png"] + [f"screenshots/{i:02}-{name}.png" for i,name in
    enumerate(["tasks", "voice", "tags", "notes", "sound", "done", "days", "move", "list", "sketch"], 1)]
for i, image in enumerate(images):
    raw = (out/image).read_bytes()
    require(raw[:8]==b"\x89PNG\r\n\x1a\n" and len(raw)<3_000_000, image)
    require(struct.unpack(">II",raw[16:24])==((1080,1920) if i else (512,512)), image)

def page(title, content):
    return """<!doctype html>
<html lang="ru"><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>""" + escape(title) + """</title><style>
*{box-sizing:border-box}body{margin:0 auto;padding:32px 5%;max-width:980px;background:#f6f5fc;color:#29263c;font:17px/1.53 system-ui,sans-serif;overflow-wrap:anywhere}
h1,h2,h3{line-height:1.2}h1{font-size:clamp(28px,5vw,40px);margin:0}h2{font-size:24px;margin:32px 0 12px}
h3{font-size:17px;color:#56468b;margin:0 0 12px}a{color:#5232bd;text-underline-offset:3px}
section{padding:20px;border-radius:18px;background:white;margin:12px 0}
header{display:flex;align-items:center;gap:18px}header img{width:78px;border-radius:19px}
nav{display:flex;flex-wrap:wrap;gap:14px;margin:18px 0}article{white-space:pre-line}
aside{display:grid;grid-template-columns:repeat(auto-fit,minmax(120px,1fr));gap:10px}aside img{width:100%;border-radius:12px}
button{border:0;border-radius:20px;background:#ede8ff;padding:9px 16px;color:#5133b1;font-weight:600;cursor:pointer;margin-top:12px}
button:hover{background:#ded3ff}small{color:#56468b}p{margin:12px 0}
@media(prefers-color-scheme:dark){body{background:#121219;color:#f4f2ff}section{background:#21212d}a,h3,small{color:#c6b6ff}}
</style><body>""" + content + "</body></html>"

parts = policy.split("\n\n")
# Only short paragraphs are section headings. A section may contain several paragraphs.
public = "".join(f"<{t}>{escape(p)}</{t}>" for i,p in enumerate(parts)
    for t in ["h1" if i==0 else "h2" if len(p)<60 else "p"])
(out/"privacy.html").write_text(page(parts[0], public.replace("ranedell@yandex.ru",
    '<a href="mailto:ranedell@yandex.ru">ranedell@yandex.ru</a>')), "utf-8")
texts = ["card.txt","moderation.txt","checklist.txt"]
for file in texts:
    (out/file).write_bytes((src/file).read_bytes())

def fields(name):
    fields = re.split(r"\n\n(?=[^\n]+\n\S)", (src/name).read_text("utf-8").strip())
    return [f.split("\n",1) for f in fields]

card = fields(texts[0])
require(len(card)==6 and all(len(f[1])<=limit for f,limit in zip(card,[30,80,4000,500,80,2048])), "Check listing fields")
require(card[5][1].startswith("https://"), "Missing privacy URL")
moderation = fields(texts[1])
require(len(moderation)==18 and len(moderation[0][1])<=180, "Check declaration")
def blocks(pairs):
    return "".join(f'<section><h3>{escape(label)}</h3><article>{escape(value)}</article>'
        '<button type="button">Скопировать</button></section>' for label,value in pairs)

gallery = "".join(f'<a href="{name}"><img src="{name}" alt="{i}"></a>' for i,name in enumerate(images[1:],1))
sha = hashlib.sha256(apk.read_bytes()).hexdigest()
info = f"""<header><img src="icon-512.png" alt=""><div><h1>Помню</h1>
<small>RuStore · Android 8+ · {version} (21) · ru.pomnyu.reminders</small></div></header>
<nav><a href="https://console.rustore.ru/">Открыть RuStore Консоль</a>
<a href="#card">Карточка</a><a href="#review">Модерация</a><a href="#steps">Проверки</a></nav>
<section><h3>Файлы для загрузки</h3>
<nav><a href="{apk.name}">{apk.name}</a><a href="icon-512.png">Иконка 512 × 512</a>
<a href="screenshots/">Скриншоты</a><a href="{escape(card[5][1])}">Публичная политика</a><a href="privacy.html">Редакция для 1.6.0</a></nav>
<aside>{gallery}</aside><p>Перед отправкой обновите публичную политику по редакции 1.6.0, проверьте напоминания и синхронизацию на телефоне.</p>
<small>SHA-256 APK · {sha}</small></section>
<h2 id="card">Карточка приложения</h2>Полезные инструменты · Бесплатно · Без рекламы и покупок
{blocks(card)}<h2 id="review">Модерация и разрешения</h2>{blocks(moderation[:11])}
<h2>Данные пользователя</h2>{blocks(moderation[11:])}
<h2 id="steps">Проверки перед публикацией</h2><section><article>{escape((src/texts[2]).read_text("utf-8"))}</article></section>"""
script = """<script>
for(const b of document.querySelectorAll('button')) b.onclick=async()=>{
 const node=b.previousElementSibling;
 try{await navigator.clipboard.writeText(node.textContent);b.textContent='Готово'}
 catch(e){const r=document.createRange();r.selectNodeContents(node);const s=getSelection();
 s.removeAllRanges();s.addRange(r);b.textContent='Нажмите Ctrl+C'}
 setTimeout(()=>b.textContent='Скопировать',2300)
}
</script>"""
(out/"index.html").write_text(page("Помню · Комплект для RuStore",info+script),"utf-8")
allowed = ["index.html", apk.name, *images, "privacy.html", *texts]
with ZipFile(archive,"w") as bundle:
    for name in allowed:
        bundle.write(out/name,name)
with ZipFile(archive) as check:
    require(check.namelist()==allowed and check.testzip() is None, "Damaged archive")
    require(hashlib.sha256(check.read(apk.name)).hexdigest()==sha,"Wrong APK in archive")
print("OK", archive.name, len(allowed), "files, APK SHA256", sha)
print("Card field lengths:", [len(value) for _,value in card])
