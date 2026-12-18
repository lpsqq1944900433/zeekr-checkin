"""Install, import credentials, or inspect the phone over authorized USB debugging."""
import argparse
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys

here = Path(__file__).resolve().parent
adb = os.environ.get("ADB") or shutil.which("adb") or str(
    Path(os.environ.get("TEMP", ".")) / "zeekr-sdk/platform-tools/adb.exe")
provider = "content://local.ashui.checkin.setup"
parser = argparse.ArgumentParser()
parser.add_argument("action", choices=["install", "import-token", "status", "test", "enable", "disable"])
parser.add_argument("--serial", required=True, help="adb devices 中对应的设备序列号")
args = parser.parse_args()
sys.stdout.reconfigure(encoding="utf-8")


def device(*command, data=None):
    result = subprocess.run([adb, "-s", args.serial, *command], input=data,
                            stdout=subprocess.PIPE, timeout=100, check=True)
    output = result.stdout.decode("utf-8", errors="replace").strip()
    if "Exception" in output or "Error while accessing provider" in output:
        raise SystemExit("手机未接受操作，请检查应用是否已安装、USB 调试是否已授权。")
    return output


def call(action):
    return device("shell", "content", "call", "--uri", provider, "--method", action)


if args.action == "install":
    print(device("install", "-r", str(here / "local/zeekr.apk")))
elif args.action == "import-token":
    raw = (here.parent / "configs/极氪本人token.txt").read_bytes()
    matches = re.findall(rb"eyJ[\w-]+\.[\w-]+\.[\w-]+", raw)
    if len(matches) != 1:
        raise SystemExit("需要一个有效的 JWT。")
    device("shell", "-T", "content", "write", "--uri", provider + "/token", data=matches[0])
    print("导入请求已发送。请用 status 查看最近的导入结果。")
else:
    print(call(args.action))
