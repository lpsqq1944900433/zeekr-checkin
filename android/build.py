"""Build the private Android client with JDK 17 and Android SDK 35 on Windows."""
from pathlib import Path
import os, re, secrets, subprocess, zipfile

here = Path(__file__).resolve().parent
local = here / "local"
local.mkdir(exist_ok=True)
sdk = Path(os.environ.get("ZEEKR_SDK", str(Path(os.environ["TEMP"]) / "zeekr-sdk")))
tools = sdk / "android-15"
platform = sdk / "android-35" / "android.jar"
jdk = Path(os.environ.get("ZEEKR_JDK", r"C:\Program Files\Java\jdk-17.0.7")) / "bin"

def run(*args):
    subprocess.run([str(x) for x in args], cwd=local, check=True)

if not (local / "signing.p12").exists():
    (local / "signing.pass").write_text(secrets.token_hex(24), encoding="ascii")
    run(jdk / "keytool.exe", "-genkeypair", "-keystore", "signing.p12", "-storepass:file",
        "signing.pass", "-alias", "local", "-keyalg", "RSA", "-keysize", "3072",
        "-validity", "10000", "-dname", "CN=Local Checkin")
core = (here.parent / "parts/core.js").read_text(encoding="utf8")
release = (here.parent / "dist/zeekr.qinglong.js").read_text(encoding="utf8")
secret = re.search(r'var ZEEKR_SECRET = "([^"]+)";', release)[1]
core = core.replace("__ZEEKR_SECRET__", secret)
assert core.strip() in release
(local / "assets").mkdir(exist_ok=True)
(local / "assets/core.js").write_text(core + "\n" + (here / "runner.js").read_text(encoding="utf8"), encoding="utf8")
run(tools / "aapt2.exe", "link", "-I", platform, "--manifest", here / "AndroidManifest.xml",
    "-A", "assets", "-o", "base.apk")
run(jdk / "javac.exe", "-source", "8", "-target", "8", "-bootclasspath",
    os.pathsep.join(map(str, [tools / "core-lambda-stubs.jar", platform])),
    "-encoding", "UTF-8", "-d", "classes", *here.glob("*.java"))
run(jdk / "java.exe", "-cp", tools / "lib/d8.jar", "com.android.tools.r8.D8",
    "--min-api", "29", "--lib", platform, "--output", ".", *(local / "classes").rglob("*.class"))
with zipfile.ZipFile(local / "base.apk", "a") as apk:
    apk.write(local / "classes.dex", "classes.dex")
run(tools / "zipalign.exe", "-f", "4", "base.apk", "aligned.apk")
signer = [jdk / "java.exe", "-jar", tools / "lib/apksigner.jar"]
run(*signer, "sign", "--ks", "signing.p12", "--ks-pass", "file:signing.pass", "--out", "zeekr.apk", "aligned.apk")
run(*signer, "verify", "zeekr.apk")
