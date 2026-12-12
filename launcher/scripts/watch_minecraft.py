"""Plan a read-only probe for the latest official Minecraft Java release."""
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import urllib.error
import urllib.request
import xml.etree.ElementTree as ET

MOJANG_MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
API_METADATA = "https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/maven-metadata.xml"
VERSION = r"[0-9]+\.[0-9]+(?:\.[0-9]+)?"
TAG = re.compile(rf"dev-mc({VERSION})-([1-9][0-9]*)-[0-9a-f]{{12}}")
REQUIRED_ASSETS = {"manifest.json", "fabric-profile.json", "BedDefense-Setup.exe", "BedDefense-Setup.exe.sha256", "SHA256SUMS.txt"}


def fetch(url):
    req = urllib.request.Request(url, headers={"User-Agent": "BedDefense-Compatibility"})
    with urllib.request.urlopen(req, timeout=20) as response:
        return response.read()


def select_release(manifest, releases):
    versions = {v["id"]: v for v in manifest["versions"] if v["type"] == "release"}
    latest = manifest["latest"]["release"]
    if latest not in versions or not re.fullmatch(VERSION, latest):
        raise ValueError(f"Unsupported format for official Minecraft release ID: {latest!r}")
    valid = []
    for release in releases:
        match = TAG.fullmatch(release["tag_name"])
        if not match or release["draft"] or not release["prerelease"] or match[1] not in versions:
            continue
        assets = {a["name"] for a in release["assets"] if a["state"] == "uploaded"}
        if REQUIRED_ASSETS <= assets and any(n.startswith("beddefense-") and n.endswith(".jar") for n in assets):
            valid.append((match[1], int(match[2]), match[0]))
    if any(mc == latest for mc, _, _ in valid):
        return latest, "supported", None
    if not valid:
        raise ValueError("No complete published Bed Defense development release to use as baseline")
    source = max(valid, key=lambda v: (versions[v[0]]["releaseTime"], v[1]))[2]
    return latest, "probe", source


def choose_api(xml, version):
    all_versions = [v.text for v in ET.fromstring(xml).findall("./versioning/versions/version")]
    line = ".".join(version.split(".")[:2])
    # Fabric can keep publishing under the major/minor coordinate for hotfixes.
    # Prefer the exact game version. A line fallback still must pass real Fabric tests.
    for target in dict.fromkeys((version, line)):
        suffix = "+" + target
        found = [v for v in all_versions if v and
                 re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+" + re.escape(suffix), v)]
        if found:
            return max(found, key=lambda v: tuple(map(int, v.removesuffix(suffix).split("."))))
    return None


def choose_loader(choices):
    versions = [c["loader"]["version"] for c in choices
                if c["loader"]["stable"] and re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+", c["loader"]["version"])]
    return max(versions, key=lambda v: tuple(map(int, v.split("."))), default=None)


def emit(**fields):
    with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as out:
        for key, value in fields.items():
            print(f"{key}={value}", file=out)


def summary(message):
    print(message)
    with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as out:
        print(message, file=out)


def detect():
    repo = os.environ["GITHUB_REPOSITORY"]
    pages = json.loads(subprocess.check_output(
        ["gh", "api", "--paginate", "--slurp", f"repos/{repo}/releases?per_page=100"], text=True))
    manifest = json.loads(fetch(MOJANG_MANIFEST))
    version, state, baseline = select_release(manifest, (r for page in pages for r in page))
    if state == "supported":
        summary(f"Minecraft {version} already has a complete published Bed Defense build.")
        emit(state=state)
        return
    try:
        loader = choose_loader(json.loads(fetch(f"https://meta.fabricmc.net/v2/versions/loader/{version}")))
    except urllib.error.HTTPError as error:
        if error.code != 404:
            raise
        loader = None
    api = choose_api(fetch(API_METADATA), version)
    if not loader or not api:
        summary(f"Minecraft {version} is new. Waiting for a matching stable Fabric Loader and API.")
        emit(state="waiting")
        return
    row = next(v for v in manifest["versions"] if v["id"] == version and v["type"] == "release")
    java = json.loads(fetch(row["url"]))["javaVersion"]["majorVersion"]
    if type(java) is not int or not 21 <= java <= 99:
        raise ValueError(f"Invalid Java major version from Minecraft metadata: {java!r}")
    emit(state=state, version=version, baseline=baseline, loader=loader, api=api, java=java)
    summary(f"Minecraft {version} has no published Bed Defense build. Testing from {baseline} with Fabric {loader} and API {api}.")


def prepare(directory, version, loader, api, java):
    source = Path(directory)
    properties = source / "gradle.properties"
    content = properties.read_text(encoding="utf-8")
    for key, value in {"minecraft_version": version, "loader_version": loader, "fabric_api_version": api}.items():
        content, count = re.subn(rf"(?m)^{key}=.*$", lambda _: f"{key}={value}", content)
        if count != 1:
            raise ValueError(f"Expected one {key} in baseline")
    properties.write_text(content, encoding="utf-8")
    metadata = source / "src/main/resources/fabric.mod.json"
    mod = json.loads(metadata.read_text(encoding="utf-8"))
    mod["depends"].update(minecraft=version, fabricloader=f">={loader}", java=f">={java}")
    metadata.write_text(json.dumps(mod, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    workflow = (source / ".github/workflows/build.yml").read_text(encoding="utf-8")
    gradle = re.search(r"(?m)^\s*gradle-version:\s*['\"]?([0-9]+\.[0-9]+(?:\.[0-9]+)?)['\"]?\s*$", workflow)
    if not gradle:
        raise ValueError("Cannot determine pinned Gradle version from the baseline workflow")
    emit(gradle=gradle[1])


if __name__ == "__main__":
    if sys.argv[1:] == ["detect"]:
        detect()
    elif len(sys.argv) == 7 and sys.argv[1] == "prepare":
        prepare(*sys.argv[2:])
    else:
        sys.exit("Usage: watch_minecraft.py detect | prepare DIR MINECRAFT LOADER API JAVA")
