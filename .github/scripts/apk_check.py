#!/usr/bin/env python3
"""
(SlothLlama 2.48, SlothLobster 1.36) Checks a built APK against what the app is allowed to be.

Usage: apk_check.py <apk> <slothllama|lobster> <aapt2> <report|strict>

Always enforced (any mode): the right package; not debuggable; no backups; no cleartext
traffic; no code hidden outside the APK's own dex files (no .dex, .jar or .apk under assets/ or
res/, and no dex anywhere but the top level); and for SlothLlama, no network permission at all.

Allowlists (enforced in strict mode, reported in report mode): every permission it asks for,
every component other apps can start without a permission, every native library, (2.55) every
app or intent it asks Android to show it (<queries>), and every provider that can grant access
to its files. A new one must be added here on purpose. (2.55) A shared user id always stops it.

(2.55) Also, for information only: the web addresses (by host) and the intents that can hand
data to another app (VIEW, SEND, SENDTO) named anywhere in the app's code, read from the dex
files' string tables, so a change between releases can be noticed. Not a defence: code can
build a string at run time. Report mode lets a build show what it holds without blocking a
release while the lists are first being settled; the sign job runs strict once the protected
environment's SLOTH_STRICT_CHECKS variable is set to "true".

It reads the APK only (aapt2's own dumps and the zip listing) and writes a summary for the run.
"""
import os
import re
import subprocess
import sys
import zipfile

ANDROID = "http://schemas.android.com/apk/res/android:"

APPS = {
    "slothllama": {
        "package": "app.localmind.assistant",
        "permissions": {
            "android.permission.RECORD_AUDIO",
            "android.permission.CAMERA",
            "android.permission.POST_NOTIFICATIONS",
            "android.permission.FOREGROUND_SERVICE",
            "android.permission.FOREGROUND_SERVICE_DATA_SYNC",
            "android.permission.FOREGROUND_SERVICE_MICROPHONE",
            "com.android.alarm.permission.SET_ALARM",
            "android.permission.READ_CALENDAR",
            # (2.99) Android's fingerprint or PIN sheet, for what you lock.
            "android.permission.USE_BIOMETRIC",
            # WorkManager's own
            "android.permission.WAKE_LOCK",
            "android.permission.RECEIVE_BOOT_COMPLETED",
            # The Lobster's signature-level hand-off
            "app.slothlobster.permission.HAND_OFF",
        },
        "exported": {
            "app.localmind.assistant.MainActivity",
            "app.localmind.assistant.AskActivity",
            "app.localmind.assistant.WikiLookupActivity",
            "app.localmind.assistant.NoteActivity",
            "app.localmind.assistant.ShareActivity",
        },
        "libs": [
            r"libllama-jni\.so", r"libllama\.so", r"libllama-common\.so", r"libmtmd\.so", r"libggml(-[A-Za-z0-9_.-]+)?\.so",
            r"libsloth-vk\.so", r"libc\+\+_shared\.so", r"libomp\.so", r"libonnxruntime\.so", r"libsherpa-onnx-[a-z-]+\.so",
            r"libkiwix\.so", r"libzim\.so", r"libicu[a-z0-9_]*\.so", r"libandroidx\.graphics\.path\.so", r"libdatastore_shared_counter\.so",
            # Each from one pinned dependency (gradle/libs.versions.toml), as the APK has carried
            # them since that feature came in; listed so the strict check passes and a new one stands out.
            r"libkiwix_wrapper\.so", r"libzim_wrapper\.so",                       # org.kiwix:libkiwix (Wikipedia, 1.99)
            r"libimage_processing_util_jni\.so", r"libsurface_util_jni\.so",      # androidx.camera:camera-core (1.87)
            r"libink\.so", r"libgraphics-core\.so",                               # androidx.ink and its androidx.graphics:graphics-core (2.21)
            r"libllm_inference_engine_jni\.so",                                   # com.google.mediapipe:tasks-genai (LiteRT models)
            r"libsqlcipher\.so",                                                  # net.zetetic:sqlcipher-android (sealed databases, 2.98)
            r"libmlkit_google_ocr_pipeline\.so",                                  # com.google.mlkit:text-recognition (Read a photo, 1.64)
        ],
        "no_network": True,
        "queries": {"package:app.slothlobster", "package:app.slothlobster.debug", "action:android.intent.action.TTS_SERVICE"},
        # (2.73) Sending a handwritten note: not exported, and its paths (res/xml/shared_files.xml)
        # reach only cache/shared, where a note file waits while it's shared.
        "uri_providers": {"androidx.core.content.FileProvider"},
        # The tablet's own drivers, never ours: a packaged copy would shadow the real one.
        "forbidden_libs": {"libOpenCL.so", "libvulkan.so", "libggml-vulkan.so"},
    },
    "lobster": {
        "package": "app.slothlobster",
        "permissions": {
            "android.permission.INTERNET",
            "android.permission.ACCESS_NETWORK_STATE",
            "android.permission.POST_NOTIFICATIONS",
            "android.permission.FOREGROUND_SERVICE",
            "android.permission.FOREGROUND_SERVICE_SPECIAL_USE",
            "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK",
            "android.permission.RECEIVE_BOOT_COMPLETED",
            "android.permission.WAKE_LOCK",
            "android.permission.SCHEDULE_EXACT_ALARM",
            "app.slothlobster.permission.HAND_OFF",
        },
        "exported": {
            "app.slothlobster.MainActivity",
            "app.slothlobster.SaveForLaterActivity",
            "app.slothlobster.OpenStoryActivity",
        },
        "libs": [r"libandroidx\.graphics\.path\.so", r"libdatastore_shared_counter\.so", r"libc\+\+_shared\.so"],
        "no_network": False,
        "queries": {"package:app.localmind.assistant", "package:app.localmind.assistant.debug",
                    "action:android.support.customtabs.action.CustomTabsService"},
        "uri_providers": set(),
        "forbidden_libs": set(),
    },
}

NETWORK = {
    "android.permission.INTERNET", "android.permission.ACCESS_NETWORK_STATE",
    "android.permission.ACCESS_WIFI_STATE", "android.permission.CHANGE_NETWORK_STATE",
}


def run(*args):
    return subprocess.run(args, check=True, capture_output=True, text=True).stdout


def boolean(value):
    """aapt2 writes booleans as true/false, or as (type 0x12)0xffffffff / 0x0."""
    v = value.strip().strip('"').lower()
    return v in ("true", "(type 0x12)0xffffffff", "0xffffffff", "-1")


def manifest(apk, aapt2):
    """(element, attributes, depth) for each element of the binary manifest, in order."""
    out = run(aapt2, "dump", "xmltree", "--file", "AndroidManifest.xml", apk)
    elements = []
    for line in out.splitlines():
        s = line.strip()
        if s.startswith("E: "):
            elements.append((s[3:].split(" ")[0], {}, len(line) - len(line.lstrip())))
        elif s.startswith("A: ") and elements:
            body = s[3:]
            m = re.match(r'([^=(]+)(?:\([^)]*\))?=(.*)', body)
            if not m:
                continue
            name, value = m.group(1), m.group(2)
            raw = re.search(r'\(Raw: "([^"]*)"\)', value)
            if raw:
                value = raw.group(1)
            elif value.startswith('"'):
                value = value.split('"')[1]
            elements[-1][1][name.replace(ANDROID, "android:")] = value
    return elements


HOST = re.compile(r"https?://([A-Za-z0-9.-]+)")
HANDOFF = {"android.intent.action.VIEW", "android.intent.action.SEND", "android.intent.action.SENDTO",
           "android.intent.action.SEND_MULTIPLE", "android.intent.action.WEB_SEARCH"}
QUIET_HOSTS = {"schemas.android.com", "www.w3.org", "ns.adobe.com", "xml.org", "www.apache.org",
               "apache.org", "json-schema.org", "purl.org", "localhost"}


def uleb(data, i):
    result = shift = 0
    while True:
        b = data[i]
        i += 1
        result |= (b & 0x7F) << shift
        if b < 0x80:
            return result, i
        shift += 7


def dex_strings(data):
    """Every string in one dex file's string table (MUTF-8, read as UTF-8 with replacement)."""
    if len(data) < 0x70 or not data.startswith(b"dex\n"):
        return
    count = int.from_bytes(data[0x38:0x3C], "little")
    table = int.from_bytes(data[0x3C:0x40], "little")
    for k in range(min(count, 2_000_000)):
        at = table + 4 * k
        if at + 4 > len(data):
            return
        off = int.from_bytes(data[at:at + 4], "little")
        if off >= len(data):
            continue
        _, start = uleb(data, off)
        end = data.find(b"\0", start)
        if end < 0:
            continue
        yield data[start:end].decode("utf-8", "replace")


def code_strings(apk, names):
    """(web hosts, hand-off intents) named in the app's dex files."""
    hosts, intents = set(), set()
    with zipfile.ZipFile(apk) as z:
        for n in names:
            if re.fullmatch(r"classes\d*\.dex", n):
                for s in dex_strings(z.read(n)):
                    if s in HANDOFF:
                        intents.add(s)
                    for m in HOST.finditer(s):
                        h = m.group(1).lower().strip(".")
                        if h and h not in QUIET_HOSTS:
                            hosts.add(h)
    return hosts, intents


def main():
    apk, app, aapt2, mode = sys.argv[1:5]
    rules = APPS[app]
    hard, soft, notes = [], [], []

    badging = run(aapt2, "dump", "badging", apk)
    package = re.search(r"package: name='([^']+)'", badging).group(1)
    if package != rules["package"] and package != rules["package"] + ".trial":
        hard.append(f"package is {package}, expected {rules['package']}")
    if "application-debuggable" in badging:
        hard.append("the app is debuggable")

    perms = set(re.findall(r"uses-permission(?:-sdk-23)?: name='([^']+)'", run(aapt2, "dump", "permissions", apk)))
    allowed = rules["permissions"] | {f"{package}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"}
    if rules["no_network"]:
        for p in sorted(perms & NETWORK):
            hard.append(f"asks for {p}: SlothLlama must never go online")
    for p in sorted(perms - allowed - (NETWORK if rules["no_network"] else set())):
        soft.append(f"permission not on the list: {p}")

    elements = manifest(apk, aapt2)
    queries_depth = None
    for tag, attrs, depth in elements:
        # (2.55) What it asks Android to let it see: inside <queries> only.
        if queries_depth is not None and depth <= queries_depth:
            queries_depth = None
        if tag == "queries":
            queries_depth = depth
            continue
        if queries_depth is not None:
            entry = None
            if tag == "package":
                entry = "package:" + attrs.get("android:name", "?")
            elif tag == "action":
                entry = "action:" + attrs.get("android:name", "?")
            elif tag == "provider":
                entry = "provider:" + attrs.get("android:authorities", "?")
            if entry and entry not in rules["queries"]:
                soft.append(f"asks to see another app, not on the list: {entry}")
            continue
        if tag == "manifest" and "android:sharedUserId" in attrs:
            hard.append(f"a shared user id ({attrs['android:sharedUserId']}): another app could share its data")
        if tag == "provider" and boolean(attrs.get("android:grantUriPermissions", "false")):
            name = attrs.get("android:name", "?")
            if name not in rules["uri_providers"]:
                soft.append(f"a provider that can grant access to its files, not on the list: {name}")
        if tag == "application":
            if boolean(attrs.get("android:debuggable", "false")):
                hard.append("android:debuggable is true")
            if boolean(attrs.get("android:allowBackup", "true")):
                hard.append("android:allowBackup isn't false")
            if boolean(attrs.get("android:usesCleartextTraffic", "false")):
                hard.append("android:usesCleartextTraffic is true")
        if tag in ("activity", "activity-alias", "service", "receiver", "provider"):
            if not boolean(attrs.get("android:exported", "false")):
                continue
            name = attrs.get("android:name", "?")
            if name.startswith("."):
                name = package + name
            permission = attrs.get("android:permission")
            if permission:
                notes.append(f"exported with a permission: {name} ({permission})")
            elif name not in rules["exported"] and name.replace(".trial", "") not in rules["exported"]:
                soft.append(f"exported without a permission and not on the list: {tag} {name}")

    with zipfile.ZipFile(apk) as z:
        names = z.namelist()
    for n in names:
        low = n.lower()
        if (low.startswith("assets/") or low.startswith("res/")) and low.endswith((".dex", ".jar", ".apk")):
            hard.append(f"code hidden in the APK: {n}")
        elif low.endswith(".dex") and "/" in n:
            hard.append(f"a dex file outside the top level: {n}")
    libs = sorted(n for n in names if n.startswith("lib/") and n.endswith(".so"))
    for n in libs:
        if not n.startswith("lib/arm64-v8a/"):
            soft.append(f"native library for another CPU: {n}")
    for n in libs:
        lib = n.rsplit("/", 1)[-1]
        if lib in rules["forbidden_libs"]:
            hard.append(f"{lib} must not be packaged")
        elif not any(re.fullmatch(p, lib) for p in rules["libs"]):
            soft.append(f"native library not on the list: {n}")

    hosts, intents = code_strings(apk, names)

    strict = mode == "strict"
    lines = [f"### APK check: {package} ({mode})", ""]
    lines += [f"- ❌ {h}" for h in hard]
    lines += [f"- {'❌' if strict else '⚠️'} {s}" for s in soft]
    lines += [f"- ℹ️ {n}" for n in notes]
    if not hard and not soft:
        lines.append("- ✅ everything on the lists")
    lines += ["", f"Permissions: {', '.join(sorted(perms)) or 'none'}",
              f"Native libraries: {', '.join(n.rsplit('/', 1)[-1] for n in libs) or 'none'}"]
    lines += ["", "<details><summary>Named in the code (information only)</summary>", "",
              f"Hand-off intents: {', '.join(sorted(intents)) or 'none'}", "",
              f"Web hosts ({len(hosts)}): {', '.join(sorted(hosts)[:80]) or 'none'}", "", "</details>"]
    summary = "\n".join(lines) + "\n"
    print(summary)
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as f:
            f.write(summary)
    if hard or (strict and soft):
        sys.exit(1)


if __name__ == "__main__":
    main()
