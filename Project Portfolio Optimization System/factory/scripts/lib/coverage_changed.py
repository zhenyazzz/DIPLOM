#!/usr/bin/env python3
import json
import os
import subprocess
import sys
import xml.etree.ElementTree as ET


def git_diff_changed_lines(git_root: str, base: str, factory_rel: str) -> set[str]:
    proc = subprocess.run(
        ["git", "-C", git_root, "diff", "--unified=0", "--diff-filter=AM", f"{base}...HEAD", "--", "*.java"],
        check=False,
        capture_output=True,
        text=True,
    )
    out = proc.stdout.splitlines()
    current = None
    need: set[str] = set()
    for line in out:
        if line.startswith("+++ b/"):
            current = line[6:].strip()
            if factory_rel and current.startswith(factory_rel + "/"):
                current = current[len(factory_rel) + 1 :]
            continue
        if not line.startswith("@@") or not current or current == "/dev/null":
            continue
        if "/src/test/" in current.replace("\\", "/"):
            continue
        parts = line.split()
        if len(parts) < 3 or not parts[2].startswith("+"):
            continue
        hunk = parts[2][1:]
        if "," in hunk:
            start_s, count_s = hunk.split(",", 1)
            start, count = int(start_s), int(count_s)
        else:
            start, count = int(hunk), 1
        if count <= 0:
            continue
        for i in range(count):
            need.add(f"{current}:{start + i}")
    return need


def index_main_sources(factory_root: str) -> dict[str, str]:
    sources: dict[str, str] = {}
    for walk_dir, _, walk_files in os.walk(factory_root):
        for name in walk_files:
            if not name.endswith(".java"):
                continue
            full = os.path.join(walk_dir, name).replace("\\", "/")
            marker = "/src/main/java/"
            if marker not in full:
                continue
            suffix = full.split(marker, 1)[1]
            sources[suffix] = os.path.relpath(full, factory_root).replace("\\", "/")
    return sources


def jacoco_line_hits(factory_root: str) -> tuple[set[str], set[str]]:
    sources = index_main_sources(factory_root)
    covered: set[str] = set()
    executable: set[str] = set()
    for dirpath, _, files in os.walk(factory_root):
        if "jacoco.xml" not in files:
            continue
        if not dirpath.replace("\\", "/").endswith("/target/site/jacoco"):
            continue
        report = os.path.join(dirpath, "jacoco.xml")
        try:
            tree = ET.parse(report)
        except ET.ParseError:
            continue
        for pkg in tree.getroot().iter("package"):
            pkg_path = pkg.get("name", "")
            for sf in pkg.findall("sourcefile"):
                name = sf.get("name")
                key = f"{pkg_path}/{name}" if pkg_path else name
                rel = sources.get(key)
                if not rel:
                    continue
                for line in sf.findall("line"):
                    nr = line.get("nr")
                    marker = f"{rel}:{nr}"
                    executable.add(marker)
                    if int(line.get("ci", "0")) > 0:
                        covered.add(marker)
    return covered, executable


def main() -> int:
    if len(sys.argv) < 3:
        print("usage: coverage_changed.py <base-ref> <threshold> [out.json]", file=sys.stderr)
        return 2
    base = sys.argv[1]
    threshold = int(sys.argv[2])
    out_json = sys.argv[3] if len(sys.argv) > 3 else ""

    factory_root = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", ".."))
    git_root = subprocess.check_output(
        ["git", "-C", factory_root, "rev-parse", "--show-toplevel"], text=True
    ).strip()
    factory_rel = os.path.relpath(factory_root, git_root).replace("\\", "/")
    if factory_rel == ".":
        factory_rel = ""

    need = git_diff_changed_lines(git_root, base, factory_rel)
    if not need:
        payload = {
            "changedLines": 0,
            "covered": 0,
            "percent": 100,
            "threshold": threshold,
            "passed": True,
        }
        print("coverage-changed: no production Java line changes; skip gate")
        if out_json:
            with open(out_json, "w", encoding="utf-8") as fh:
                json.dump(payload, fh)
        return 0

    covered, executable = jacoco_line_hits(factory_root)
    need_exec = need & executable
    if not need_exec:
        payload = {
            "changedLines": 0,
            "covered": 0,
            "percent": 100,
            "threshold": threshold,
            "passed": True,
            "skippedNonExecutable": len(need),
        }
        print("coverage-changed: no executable changed Java lines in JaCoCo reports; skip gate")
        if out_json:
            with open(out_json, "w", encoding="utf-8") as fh:
                json.dump(payload, fh)
        return 0

    hit = len(need_exec & covered)
    total = len(need_exec)
    percent = int((hit * 100) / total) if total else 100
    passed = percent >= threshold
    skipped = len(need) - total
    print(
        f"coverage-changed: {hit}/{total} executable changed lines covered ({percent}%), "
        f"threshold {threshold}% (skipped {skipped} non-executable)"
    )
    payload = {
        "changedLines": total,
        "covered": hit,
        "percent": percent,
        "threshold": threshold,
        "passed": passed,
        "skippedNonExecutable": skipped,
    }
    if out_json:
        with open(out_json, "w", encoding="utf-8") as fh:
            json.dump(payload, fh)
    return 0 if passed else 1


if __name__ == "__main__":
    raise SystemExit(main())
