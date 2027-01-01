#!/usr/bin/env python3
"""(3.0.3) Starts the finished app on a real Android, as it is on a tablet in use.

Everything else that checks SlothLlama runs on a stand-in for Android, in one process, and seals its own data first. That
is how 2.98.0 to 3.0.0 went out stopping at every start after the first once everything was sealed. This one installs the
release APK on an emulator, fills it (src/androidTest/SeedDevice: notes, chats, a document, projects, one locked thing of each
kind, everything sealed), stops it, and starts it cold, again and again. It has to still be there each time.

  start_check.py prepare <app-release.apk> <seed.apk> <out dir> [<app-trial.apk>]
      Copies made for the emulator: its processor's libraries in place of the tablet's, taken from the same library
      files the build used (found in Gradle's cache), and signed with the public debug key. They can't be installed on a
      tablet. llama.cpp is only built for the tablet, so nothing here loads a model.
  start_check.py run <dir> [--log <file>]
      Exit: 0 it started every time; 1 it didn't; 2 the emulator couldn't be used (not the app's fault).

Only the standard library and the Android SDK's own tools. It never sees the signing key.
"""
import os, re, shutil, subprocess, sys, tempfile, time, zipfile
from pathlib import Path

PACKAGE, TRIAL = "app.localmind.assistant", "app.localmind.assistant.trial"
ACTIVITY = "app.localmind.assistant.MainActivity"
IMAGE = "system-images;android-36;google_atd;x86_64"
ABI = "x86_64"
NEEDED = {"libsqlcipher.so"}
STARTS = 3
SDK = Path(os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or "")
ROOT = Path(__file__).resolve().parents[2]


class NoEmulator(Exception):
    """The emulator, not the app."""


def fail(text):
    print(f"::error::{text}")
    return 1


# --- prepare ---

def libraries(names):
    """The emulator's build of each library, from the AARs Gradle fetched."""
    found, home = {}, Path(os.environ.get("GRADLE_USER_HOME") or Path.home() / ".gradle")
    for aar in sorted(home.glob("caches/modules-2/files-2.1/**/*.aar")):
        try:
            with zipfile.ZipFile(aar) as z:
                for n in z.namelist():
                    base = n.rsplit("/", 1)[-1]
                    if f"/{ABI}/" in n and base in names and base not in found:
                        found[base] = z.read(n)
        except zipfile.BadZipFile:
            continue
    return found


def remake(apk, out, libs):
    tools = SDK / "build-tools/36.0.0"
    with tempfile.TemporaryDirectory() as d:
        loose = Path(d) / "loose.apk"
        with zipfile.ZipFile(apk) as src, zipfile.ZipFile(loose, "w") as dst:
            for i in src.infolist():
                if i.filename.startswith("lib/") or re.fullmatch(r"META-INF/[^/]+\.(SF|RSA|DSA|EC|MF)", i.filename):
                    continue
                dst.writestr(i, src.read(i), compress_type=i.compress_type)
            for name, data in sorted(libs.items()):
                dst.writestr(zipfile.ZipInfo(f"lib/{ABI}/{name}"), data, compress_type=zipfile.ZIP_STORED)
        subprocess.run([tools / "zipalign", "-P", "16", "-f", "4", loose, out], check=True)
    subprocess.run([tools / "apksigner", "sign", "--ks", ROOT / "android-project/app/debug.keystore", "--ks-pass", "pass:android", out], check=True)


def prepare(release, seed, out, trial=None):
    out = Path(out)
    out.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(release) as z:
        wanted = {n.rsplit("/", 1)[-1] for n in z.namelist() if n.startswith("lib/")}
    libs = libraries(wanted)
    if NEEDED - libs.keys():
        return fail(f"No {ABI} build of {', '.join(sorted(NEEDED - libs.keys()))} in Gradle's cache")
    remake(release, out / "app.apk", libs)
    remake(seed, out / "seed.apk", {})
    if trial and Path(trial).is_file():
        remake(trial, out / "trial.apk", libs)
    print(f"Ready in {out}: {len(libs)} libraries for the emulator; not in it: {', '.join(sorted(wanted - libs.keys()))}")
    return 0


# --- run ---

class Device:
    def __init__(self, log):
        self.fast = os.access("/dev/kvm", os.R_OK | os.W_OK)
        # Without the machine's help an emulator is some thirty times slower: everything waits longer.
        self.patience = 1 if self.fast else 8
        self.log, self.process = log, None

    def adb(self, *args, timeout=60, check=False):
        try:
            r = subprocess.run([SDK / "platform-tools/adb", *args], capture_output=True, text=True, errors="replace", timeout=timeout * self.patience)
        except subprocess.TimeoutExpired:
            raise NoEmulator(f"adb {' '.join(map(str, args))[:80]} didn't answer")
        if check and r.returncode:
            raise NoEmulator(f"adb {' '.join(map(str, args))[:80]}: {(r.stderr or r.stdout).strip()[-300:]}")
        return r.stdout.replace("\r", "")

    def shell(self, command, timeout=60):
        return self.adb("shell", command, timeout=timeout)

    def boot(self):
        manager = SDK / "cmdline-tools/latest/bin"
        try:
            # --install names the packages; "yes" answers the licence of the image.
            yes = "y\n" * 50
            subprocess.run([manager / "sdkmanager", "--install", "emulator", "platform-tools", IMAGE], input=yes, text=True, check=True, stdout=subprocess.DEVNULL, timeout=1200)
            subprocess.run([manager / "avdmanager", "create", "avd", "-n", "start-check", "-k", IMAGE, "-d", "pixel_tablet", "--force"],
                           input="no\n", text=True, check=True, stdout=subprocess.DEVNULL, timeout=120)
        except (subprocess.SubprocessError, OSError) as e:
            raise NoEmulator(f"Android's emulator couldn't be installed: {e}")
        env = dict(os.environ, **({} if self.fast else {"ANDROID_I_WANT_MY_TCG": "yes"}))
        args = ["-avd", "start-check", "-no-window", "-no-audio", "-no-boot-anim", "-no-snapshot", "-no-metrics", "-gpu", "swiftshader_indirect",
                "-memory", "2560", "-cores", "2", "-partition-size", "6000", "-accel", "on" if self.fast else "off"]
        self.process = subprocess.Popen([SDK / "emulator/emulator", *args], env=env, stdout=self.log, stderr=subprocess.STDOUT)
        self.up()
        self.adb("root", check=True)
        time.sleep(5)
        self.adb("wait-for-device", check=True)
        self.shell("settings put global hide_error_dialogs 1; settings put global window_animation_scale 0; svc power stayon true; input keyevent WAKEUP; wm dismiss-keyguard")
        if not self.fast:
            # Android's own time limits would stop a slow start as if it hung.
            self.shell("settings put global system_server_watchdog_timeout_ms 600000; setprop ro.hw_timeout_multiplier 20; setprop pm.dexopt.install skip; stop; sleep 2; setprop sys.boot_completed 0; start")
            self.up()
            time.sleep(30)

    def up(self):
        end = time.time() + 180 * self.patience
        while time.time() < end:
            if self.process.poll() is not None:
                raise NoEmulator(f"the emulator stopped ({self.process.returncode})")
            if self.shell("getprop sys.boot_completed").strip() == "1" and ": found" in self.shell("service check activity") and ": found" in self.shell("service check package"):
                time.sleep(5 * self.patience)
                return
            time.sleep(4)
        raise NoEmulator("Android didn't finish starting")

    def install(self, apk):
        out = self.adb("install", "-r", "-g", "-t", "--no-streaming", str(apk), timeout=180)
        if "Success" not in out:
            raise NoEmulator(f"{apk.name} wasn't installed: {out.strip()[-300:]}")

    def stop(self):
        if self.process and self.process.poll() is None:
            self.process.terminate()
            try:
                self.process.wait(30)
            except subprocess.TimeoutExpired:
                self.process.kill()
                self.process.wait(10)


def crashes(device, package):
    return set(device.shell(f"ls /data/data/{package}/files/crashes 2>/dev/null").split())


def trace(text, package):
    """The crash's own lines from the log."""
    lines = [l for l in text.splitlines() if "AndroidRuntime" in l or "DEBUG   :" in l or f"ANR in {package}" in l]
    return "\n".join(l.split(": ", 1)[-1][:200] for l in lines[:40])


def start(device, package, sees):
    """Starts [package] cold. None when it opened and stayed; otherwise what happened."""
    before = crashes(device, package)
    device.shell(f"am force-stop {package}")
    device.adb("logcat", "-c")
    device.shell(f"am start -n {package}/{ACTIVITY}", timeout=90)
    shown, end = False, time.time() + 40 * device.patience
    while time.time() < end and not shown:
        time.sleep(1)
        shown = f"Displayed {package}/" in device.adb("logcat", "-d", "-s", "ActivityTaskManager:I")
        if "FATAL EXCEPTION" in device.adb("logcat", "-d", "-b", "crash"):
            break
    # What it does just after opening (databases, the index, the sealed files) has its time too.
    first = device.shell(f"pidof {package}").strip()
    time.sleep(12 * min(device.patience, 3))
    now, log = device.shell(f"pidof {package}").strip(), device.adb("logcat", "-d", "-b", "main,system,crash")
    new = crashes(device, package) - before
    if not first or now != first or new or f"Process: {package}" in log:
        return "it stopped\n" + (trace(log, package) or "no trace in the log")
    if not shown:
        return "its first page never showed"
    for _ in range(4):
        device.shell("uiautomator dump /data/local/tmp/page.xml", timeout=40)
        page = device.shell("cat /data/local/tmp/page.xml")
        missing = [w for w in sees if f'text="{w}"' not in page]
        if not missing:
            return None
        time.sleep(3)
    return f"its first page doesn't say {', '.join(missing)}"


def check(device, folder):
    device.install(folder / "app.apk")
    device.install(folder / "seed.apk")
    said = device.shell(f"am instrument -w {PACKAGE}.test/androidx.test.runner.AndroidJUnitRunner", timeout=240)
    if "OK (1 test)" not in said:
        return f"It couldn't be filled with data on a real Android:\n{said.strip()[-2500:]}"
    print("Filled: notes, chats, a document, projects, three locked things, all sealed")
    for n in range(1, STARTS + 1):
        wrong = start(device, PACKAGE, ["Home", "Chat 0", "Ask my tablet"])
        if wrong:
            return f"Start {n} with everything sealed: {wrong}"
        print(f"Start {n} with everything sealed: open, and still there")
    for db in ("localmind.db", "library.db", "recall.db"):
        if "SQLite format 3" in device.shell(f"head -c 15 /data/data/{PACKAGE}/databases/{db}"):
            return f"{db} isn't sealed after {STARTS} starts"
    if (folder / "trial.apk").is_file():
        device.shell(f"am force-stop {PACKAGE}")
        device.install(folder / "trial.apk")
        for n in (1, 2):
            wrong = start(device, TRIAL, ["Home"])
            if wrong:
                return f"The trial's start {n}: {wrong}"
        print("The trial, new: open twice")
    return None


def why(log_path, since):
    """What the emulator itself said, for the job's own log: its errors, or else its last lines."""
    with open(log_path, "rb") as f:
        f.seek(since)
        lines = [l.rstrip()[:300] for l in f.read().decode("utf-8", "replace").splitlines() if l.strip()]
    wrong = [l for l in lines if re.search(r"ERROR|FATAL|PANIC", l)]
    free = shutil.disk_usage(tempfile.gettempdir()).free // 2**20
    return "\n".join(["The emulator said:", *(f"  {l}" for l in (wrong or lines)[-15:]), f"  ({free:,} MB of disk free)"])


def run(folder, log_path):
    # avdmanager and the emulator look for the device in different places when XDG_CONFIG_HOME is set, as on GitHub's
    # machines: the emulator stopped at once, not finding it. Both take this one.
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as avds, open(log_path, "ab") as log:
        os.environ["ANDROID_AVD_HOME"] = avds
        for attempt in (1, 2):
            since = os.path.getsize(log_path)
            device = Device(log)
            print(f"Starting Android 16 ({'with' if device.fast else 'without'} the machine's help)", flush=True)
            try:
                device.boot()
                wrong = check(device, Path(folder))
                if wrong:
                    try:
                        log.write(device.adb("logcat", "-d").encode())
                    except NoEmulator:
                        pass
                    print(wrong)
                    return fail("The app doesn't start on a real Android: " + wrong.splitlines()[0])
                print("It started every time")
                return 0
            except NoEmulator as e:
                print(f"::warning::Try {attempt} of 2: {e}")
                print(why(log_path, since))
            finally:
                device.stop()
            time.sleep(5)
    print("::error::The emulator couldn't be used, so the start check didn't run (not the app's fault)")
    return 2


def main(a):
    if len(a) >= 4 and a[0] == "prepare":
        return prepare(*a[1:5])
    if len(a) >= 2 and a[0] == "run":
        return run(a[1], a[3] if a[2:3] == ["--log"] and len(a) > 3 else "start-check.log")
    print(__doc__)
    return 1


if __name__ == "__main__":
    sys.stdout.reconfigure(line_buffering=True)
    sys.exit(main(sys.argv[1:]))
