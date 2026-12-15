#!/usr/bin/env python3
"""Shows which outside code in this project has a newer version. It only reports; it never changes anything.

    python3 tools/updates/check.py          (all)
    python3 tools/updates/check.py --new    (only what is out of date)

Two sources:
* the libraries in build.gradle and app/build.gradle, looked up on Google's Maven and Maven Central;
* code and data copied into the project, listed in tools/updates/copied.json (source, version or commit, date, our own
  changes). After updating a copy, change its entry there.

Only final releases count (no alpha, beta, rc). "hold" in copied.json keeps a library on one line, with the reason.
Needs Python 3, git and the internet.
Exit code: 0 all current, 1 something is newer, 2 a lookup failed.
"""
import html
import json
import os
import re
import subprocess
import sys
import urllib.error
import urllib.request
from concurrent.futures import ThreadPoolExecutor

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
MAVEN = ("https://dl.google.com/android/maven2", "https://repo1.maven.org/maven2")
UNSTABLE = re.compile(r"(alpha|beta|rc|cr|dev|eap|snapshot|preview|canary|[.\-]m\d|[.\-]b\d|-pre)", re.I)


def get(url):
    request = urllib.request.Request(url, headers={"User-Agent": "update-check"})
    with urllib.request.urlopen(request, timeout=30) as answer:
        return answer.read().decode("utf-8", "replace")


def read(path):
    with open(os.path.join(ROOT, path), encoding="utf-8") as file:
        return file.read()


def key(version):
    """Sorts versions by their numbers: 1.10.0 after 1.9.2."""
    return [int(n) for n in re.findall(r"\d+", version)]


def flavour(version):
    """The word at the end, e.g. "android" in 33.7.2-android: only versions with the same one are compared."""
    match = re.search(r"-([a-z]+)$", version)
    return match.group(1) if match else ""


def newest(versions, current, line=""):
    fit = [v for v in versions if not UNSTABLE.search(v) and flavour(v) == flavour(current) and v.startswith(line)]
    return max(fit, key=key, default=None)


def maven(group, artifact, current, line=""):
    for base in MAVEN:
        try:
            xml = get(f"{base}/{group.replace('.', '/')}/{artifact}/maven-metadata.xml")
        except urllib.error.HTTPError as error:
            if error.code == 404:
                continue
            raise
        return newest(re.findall(r"<version>([^<]+)</version>", xml), current, line)
    raise LookupError("not on Google's Maven or Maven Central")


def gradle_libraries():
    """(group, artifact, version) of every library and plugin with a version in the build files."""
    found = set()
    for path in ("build.gradle", "app/build.gradle", "baselineprofile/build.gradle"):
        if not os.path.exists(os.path.join(ROOT, path)):
            continue
        text = re.sub(r"^\s*//.*$", "", read(path), flags=re.M)
        found.update(re.findall(r"['\"]([\w.\-]+):([\w.\-]+):(\d[\w.\-]*)['\"]", text))
        for plugin, version in re.findall(r"id\s+['\"]([\w.\-]+)['\"]\s+version\s+['\"]([^'\"]+)['\"]", text):
            found.add((plugin, plugin + ".gradle.plugin", version))
    return sorted(found)


def check_library(library, hold):
    group, artifact, version = library
    name = group if artifact.endswith(".gradle.plugin") else f"{group}:{artifact}"
    rule = hold.get(name, {})
    return name, version, maven(group, artifact, version, rule.get("line", "")), rule.get("why", "")


def check_copy(entry):
    """(name, ours, newest or None when current, note)"""
    name, ours, how = entry["name"], entry["version"], entry["check"]
    kind, note = how["kind"], ""
    if kind == "tags":
        # git instead of GitHub's API, which allows only 60 requests an hour
        out = subprocess.run(["git", "ls-remote", "--tags", "--refs", f"https://github.com/{how['repo']}"],
                             capture_output=True, text=True, timeout=60, check=True).stdout
        tags = [line.rsplit("refs/tags/", 1)[1] for line in out.splitlines()]
        tags = [t.lstrip("v") for t in tags if re.fullmatch(how.get("pattern", r"v?\d+(\.\d+)+"), t)]
        return name, ours, newest(tags, ours), note
    if kind == "commits":
        new = set()
        for path in how["paths"]:  # the feed holds the last 20 changes of the folder or file
            feed = get(f"https://github.com/{how['repo']}/commits/HEAD/{path}.atom")
            for item in re.findall(r"<entry>(.*?)</entry>", feed, re.S):
                when = re.search(r"<updated>([^<]+)", item).group(1)
                if when > how["since"]:
                    new.add((when[:10], html.unescape(re.search(r"<title>\s*(.*?)\s*</title>", item, re.S).group(1))[:110]))
        new = sorted(new, reverse=True)
        if not new:
            return name, ours, ours, note
        note = "\n".join(f"    {when}  {text}" for when, text in new[:8]) + ("\n    ..." if len(new) > 8 else "")
        return name, ours, f"{len(new)} newer change{'s' if len(new) > 1 else ''}", note
    if kind == "crate":
        crate = how["crate"]
        prefix = f"{crate[:2]}/{crate[2:4]}" if len(crate) > 3 else f"{len(crate)}/{crate[0]}" if len(crate) == 3 else str(len(crate))
        rows = [json.loads(line) for line in get(f"https://index.crates.io/{prefix}/{crate}").splitlines() if line]
        return name, ours, newest([r["vers"] for r in rows if not r["yanked"]], ours, how.get("line", "")), how.get("why", "")
    if kind == "gradle":
        return name, ours, json.loads(get("https://services.gradle.org/versions/current"))["version"], note
    if kind == "held":
        return name, ours, ours, how["why"]
    raise LookupError("unknown check: " + kind)


def own_version(entry):
    """The version as written in the project, where a file says it; copied.json must agree."""
    where = entry.get("file")
    if not where:
        return None
    match = re.search(where["pattern"], read(where["path"]))
    return match.group(1) if match else "not found"


def main():
    only_new = "--new" in sys.argv[1:]
    data = json.loads(read("tools/updates/copied.json"))
    jobs = [("Libraries (build.gradle)", lambda lib=lib: check_library(lib, data["hold"]), lib[0] + ":" + lib[1]) for lib in gradle_libraries()]
    jobs += [("Copied into the project", lambda e=e: check_copy(e), e["name"]) for e in data["copies"]]

    def run(job):
        try:
            return job[0], job[1](), None
        except Exception as error:  # one failed lookup must not hide the others
            return job[0], (job[2], "?", None, ""), f"{type(error).__name__}: {error}"

    with ThreadPoolExecutor(8) as pool:
        results = list(pool.map(run, jobs))
    newer = failed = 0
    section = None
    for title, (name, ours, latest, note), error in results:
        if error or latest is None:
            state, failed = f"lookup failed ({error or 'no release found'})", failed + 1
        elif key(latest) > key(ours) or "newer change" in latest:
            state, newer = f"NEW: {latest}", newer + 1
        else:
            state, note = "current", note if not only_new else ""
        if only_new and state == "current":
            continue
        if title != section:
            print(("" if section is None else "\n") + title)
            section = title
        print(f"  {name:58} {ours:24} {state}" + (("\n" + note) if note.startswith("    ") else f"  ({note})" if note else ""))
    for entry in data["copies"]:
        real = own_version(entry)
        if real is not None and real != entry["version"]:
            print(f"\ncopied.json says {entry['name']} {entry['version']}, but the project has {real}")
            failed += 1
    print(f"\n{newer} newer, {failed} problems, {len(results)} checked")
    sys.exit(2 if failed else 1 if newer else 0)


if __name__ == "__main__":
    main()
