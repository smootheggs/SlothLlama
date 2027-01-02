#!/usr/bin/env python3
"""(2.99.1) The real app's pages, run on R8's shrunk code without a device.

    python3 -I android-project/scripts/shrunk_check.py [-PsqlcipherHost=DIR] [TestClass ...]

R8 takes out what it can't see being used, and a mistake shows only when the app reaches it. Here R8 shrinks
the app's classes for the JVM with the trial build's own rules, and the screen check, its walks and its store
tests run on the result, each class in its own JVM. Run it after changing a keep rule, a library or AGP.

It needs the trial built first (gradle :app:assembleTrial), for its rules. What it can't reach is Android's own side:
the native libraries' look-ups are r8_check.py's job, and the rest is the trial build's, on a tablet.
"""
import glob
import os
import re
import shutil
import subprocess
import sys
import tempfile
import zipfile

PROJECT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
APP = os.path.join(PROJECT, "app")
PACKAGE = "app.localmind.assistant."
PAGES = ["ScreenCheckTabletJourneys", "ScreenCheckUprightTabletJourneys", "ScreenCheckBigTabletJourneys", "ScreenCheckPhoneJourneys",
         "ScreenCheckFields", "LenovoY700Upright", "LenovoY700Sideways", "GalaxyS25PlusUpright", "GalaxyS25PlusSideways",
         "TabS11UltraUpright", "TabS11UltraSideways", "ScreenCheckUprightPages", "ScreenCheckSidewaysPages", "ScreenCheckTabletUprightPages"]
# These use the app's stores directly and their tests' names hold spaces, which R8's tracer won't read: the
# app's own data classes are kept whole for them, and the libraries under them (Room, SQLCipher, JSON) are shrunk.
STORES = ["ScreenCheckSealed", "ScreenCheckSealedDb", "ScreenCheckLocks", "ScreenCheckRecall", "ScreenCheckKept", "ScreenCheckPaper", "ScreenCheckSuggest"]
KEPT_FOR_STORES = """
-keep class app.localmind.assistant.* { *; }
-keep class app.localmind.assistant.data.** { *; }
-keep class app.localmind.assistant.domain.** { *; }
-keep class app.localmind.assistant.di.** { *; }
-keep class app.localmind.assistant.ui.notes.** { *; }
-keep class androidx.room.Room { *; }
-keep class androidx.room.RoomDatabase$Builder { *; }
"""

INIT = """
gradle.projectsEvaluated {
  rootProject.project(':app') { p ->
    p.tasks.named('testDebugUnitTest') { t ->
      doFirst {
        new File('%(tmp)s/cp.txt').text = t.classpath.files.join('\\n')
        new File('%(tmp)s/props.txt').text = t.systemProperties.collect { k, v -> "-D$k=$v" }.join('\\n')
      }
    }
    p.tasks.register('shrunkCheckLibraries') {
      def c = p.configurations.getByName('debugRuntimeClasspath').incoming.artifactView {
        attributes { attribute(Attribute.of('artifactType', String), 'android-classes-jar') }
      }.files
      inputs.files(c)
      doLast { new File('%(tmp)s/libraries.txt').text = c.files.join('\\n') }
    }
  }
}
"""


def run(what, *command, log=None, **more):
    print(f"{what}…", flush=True)
    with open(log, "w") as out:
        if subprocess.run(command, stdout=out, stderr=subprocess.STDOUT, **more).returncode:
            print("".join(open(log).readlines()[-25:]))
            sys.exit(f"{what}: failed (all of it is in {log})")


def lines(path):
    with open(path) as f:
        return [x for x in f.read().split("\n") if x]


def is_code(n):
    return n.endswith(".class") and not n.startswith("META-INF/") and not n.endswith("module-info.class")


def merge(jars, out, wanted):
    """One jar of several; the first to hold a name wins, as on a class path."""
    seen = set()
    with zipfile.ZipFile(out, "w") as o:
        for jar in jars:
            with zipfile.ZipFile(jar) as z:
                for n in z.namelist():
                    if n not in seen and not n.endswith("/") and wanted(n):
                        seen.add(n)
                        o.writestr(n, z.read(n))
    return seen


def main():
    options = [a for a in sys.argv[1:] if a.startswith("-P")]
    asked = [a for a in sys.argv[1:] if not a.startswith("-")]
    unknown = [a for a in asked if a not in PAGES + STORES]
    if unknown:
        sys.exit(f"Not one of its tests: {', '.join(unknown)}")
    rules = os.path.join(APP, "build/outputs/mapping/trial/configuration.txt")
    if not os.path.isfile(rules):
        sys.exit("Build the trial first: gradle :app:assembleTrial")
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or sys.exit("ANDROID_HOME isn't set")
    android = os.path.join(sdk, "platforms/android-36/android.jar")
    home = os.environ.get("GRADLE_USER_HOME", os.path.expanduser("~/.gradle"))
    with open(os.path.join(PROJECT, "gradle/libs.versions.toml")) as f:
        agp = re.search(r'^agp\s*=\s*"([^"]+)"', f.read(), re.M).group(1)
    # R8 as AGP brings it, so it's the very one that shrinks the APK.
    r8 = glob.glob(f"{home}/caches/modules-2/files-2.1/com.android.tools.build/builder/{agp}/*/builder-{agp}.jar")
    if not r8:
        sys.exit(f"R8 (in AGP {agp}'s builder) isn't in Gradle's cache")
    tmp = tempfile.mkdtemp(prefix="shrunk-")
    at = lambda name: os.path.join(tmp, name)
    with open(at("init.gradle"), "w") as f:
        f.write(INIT % {"tmp": tmp})
    # One small test, to have everything compiled and the class path written down.
    run("Compiling", "gradle", "-I", at("init.gradle"), ":app:shrunkCheckLibraries", ":app:testDebugUnitTest", "-PdevicePreviews", *options,
        "--tests", "*.LocksUnitTests", "--console=plain", log=at("gradle.log"), cwd=PROJECT)
    if not os.path.isfile(at("cp.txt")):
        run("Once more, for the class path", "gradle", "-I", at("init.gradle"), ":app:cleanTestDebugUnitTest", ":app:testDebugUnitTest", "-PdevicePreviews",
            *options, "--no-build-cache", "--tests", "*.LocksUnitTests", "--console=plain", log=at("gradle.log"), cwd=PROJECT)
    path = lines(at("cp.txt"))
    own = set(lines(at("libraries.txt")))
    ours = [p for p in path if p.endswith(".jar") and (p in own or "/runtime_app_classes_jar/" in p or "/compile_and_runtime_r_class_jar/" in p)]
    names = set(filter(is_code, merge(ours, at("app.jar"), lambda n: is_code(n) or not n.endswith(".class") and not n.startswith(("META-INF/proguard", "META-INF/com.android.tools")))))
    # The tests' own part, without the copies of the app's classes that come along with some resources.
    rest = []
    os.mkdir(at("rest"))
    for i, p in enumerate(p for p in path if p not in ours):
        if p.endswith(".jar"):
            with zipfile.ZipFile(p) as z:
                if any(n in names for n in z.namelist()):
                    clean = at(f"rest/{i}-{os.path.basename(p)}")
                    merge([p], clean, lambda n: n not in names)
                    p = clean
        rest.append(p)
    merge([p for p in rest if p.endswith(".jar")], at("tests-libraries.jar"), is_code)
    folders = [p for p in rest if not p.endswith(".jar")]
    tests = next(p for p in folders if os.path.isdir(os.path.join(p, PACKAGE.replace(".", "/"))))
    with zipfile.ZipFile(at("tests.jar"), "w") as o:
        for d, _, files in os.walk(tests):
            for n in files:
                if n.endswith(".class") and " " not in n and re.search("ScreenCheck|DevicePreviews|Journeys|FakeFinger|WordsSample|MeaningSample|PaperSample|LenovoY700|GalaxyS25|TabS11", n) \
                        and not set(re.split(r"[.$]", n)) & set(STORES):
                    o.write(os.path.join(d, n), os.path.relpath(os.path.join(d, n), tests))
    # A java.library.path in the environment's options would be the tests' too: none is passed on.
    java = ["java", "-Xmx3500m", "-cp", r8[0]]
    run("Finding what the tests touch", *java, "com.android.tools.r8.tracereferences.TraceReferences", "--keep-rules", "--allowobfuscation", "--lib", android,
        "--target", at("app.jar"), "--source", at("tests.jar"), "--source", at("tests-libraries.jar"),
        "--map-diagnostics:MissingDefinitionsDiagnostic", "error", "info", "--output", at("tests.pro"), log=at("trace.log"))
    print_to = re.compile("^-print(configuration|mapping|usage|seeds)")
    with open(rules) as f, open(at("rules.pro"), "w") as o:
        o.writelines(x for x in f if not print_to.match(x))
        # What R8 is told for an APK by its lowest Android version.
        o.write("\n-assumevalues class android.os.Build$VERSION { public static final int SDK_INT return 33..1000; }\n-ignorewarnings\n")
        # Robolectric loads Kotlin's library apart from the app, so nothing of the app's may be merged into it. Only here.
        o.write("-keep class kotlin.** { *; }\n")
    status = 0
    for group, extra in ((PAGES, ""), (STORES, KEPT_FOR_STORES)):
        wanted = [t for t in group if not asked or t in asked]
        if not wanted:
            continue
        with open(at("extra.pro"), "w") as o:
            o.write(extra)
        small = at("shrunk.jar")
        run("Shrinking", *java, "com.android.tools.r8.R8", "--release", "--classfile", "--lib", android, "--classpath", at("tests-libraries.jar"),
            "--pg-conf", at("rules.pro"), "--pg-conf", at("tests.pro"), "--pg-conf", at("extra.pro"), "--output", small, at("app.jar"), log=at("r8.log"))
        with zipfile.ZipFile(small) as z:
            print(f"{sum(map(is_code, names)):,} classes before, {sum(map(is_code, z.namelist())):,} after")
        classpath = os.pathsep.join(folders + [small] + [p for p in rest if p.endswith(".jar")])
        for t in wanted:
            log = at(t + ".log")
            with open(log, "w") as out:
                bad = subprocess.run(["java", "-Xmx2800m", "-ea", *lines(at("props.txt")), "--add-opens=java.base/java.io=ALL-UNNAMED", "-Dfile.encoding=UTF-8",
                                      "-Duser.country=US", "-Duser.language=en", "-cp", classpath, "org.junit.runner.JUnitCore", PACKAGE + t],
                                     stdout=out, stderr=subprocess.STDOUT, cwd=APP).returncode
            said = [x.split("(app.")[0] for x in lines(log) if re.match(r"OK \(|Tests run:|\d+\) ", x)][-4:]
            print(f"{'✗' if bad else '✓'} {t}: {'; '.join(said) or 'it stopped'}", flush=True)
            status |= bool(bad)
    if status:
        sys.exit(f"Something fails on the shrunk code. The logs are in {tmp}")
    shutil.rmtree(tmp)


if __name__ == "__main__":
    main()
