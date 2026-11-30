# Copyright (c) 2026 ifielsc
# SPDX-License-Identifier: MIT

"""Check P0 document structure and traceability, without running the application."""

import json
import os
import re
import sys
from pathlib import Path
from urllib.parse import unquote, urlsplit


ROOT = Path(__file__).resolve().parents[2]
ERRORS = []


def require(condition, message):
    if not condition:
        ERRORS.append(message)


def read(path):
    try:
        return path.read_text(encoding="utf-8")
    except (OSError, UnicodeError) as error:
        ERRORS.append(f"Cannot read {path.relative_to(ROOT)}: {error}")
        return ""


def rows(text, pattern):
    return re.findall(r"^\| (" + pattern + r") \|", text, re.MULTILINE)


def prose(text, name):
    output = []
    fence = None
    for line in text.splitlines():
        match = re.match(r"^\s*(`{3,}|~{3,})", line)
        if match:
            marker = match.group(1)
            if fence is None:
                fence = marker
            elif marker[0] == fence[0] and len(marker) >= len(fence):
                fence = None
        elif fence is None:
            output.append(line)
    require(fence is None, f"Unclosed code fence: {name}")
    return "\n".join(output)


def main():
    manifest = json.loads(read(ROOT / "document/reference/p0-baseline.json"))
    documents = []
    for base, directories, filenames in os.walk(ROOT):
        directories[:] = [d for d in directories if d not in {".git", "node_modules", "target", "dist"}]
        documents.extend(Path(base) / name for name in filenames if name.endswith(".md"))
    documents.sort()
    links = 0
    for path in documents:
        name = path.relative_to(ROOT).as_posix()
        body = read(path)
        require(body.startswith("# "), f"Missing title: {name}")
        require("\ufffd" not in body, f"Invalid replacement character: {name}")
        for target in re.findall(r"\[[^\]\n]+\]\(([^)\n]+)\)", prose(body, name)):
            target = target.strip().strip("<>")
            url = urlsplit(target)
            if url.scheme or url.netloc:
                require(url.scheme in {"https", "http", "mailto"},
                        f"Nonportable link: {name}: {target}")
                continue
            links += 1
            resolved = (path.parent / unquote(url.path)).resolve() if url.path else path
            require(resolved.is_relative_to(ROOT), f"Link leaves repository: {name}: {target}")
            require(resolved.is_file(), f"Broken link: {name}: {target}")
            if url.fragment and resolved.is_file():
                # Explicit anchors are the convention for fragment links in these docs.
                fragment = unquote(url.fragment)
                dest = read(resolved)
                require(f'id="{fragment}"' in dest, f"Missing explicit anchor: {name}: {target}")

    localized = {}
    for locale in manifest["locales"]:
        base = ROOT / "document" / locale / "design"
        actual = {p.relative_to(base).as_posix() for p in base.rglob("*.md")}
        require(actual == set(manifest["design_documents"]), f"Document set differs: {locale}")
        localized[locale] = {name: read(base / name) for name in manifest["design_documents"]}
        decisions = rows(localized[locale]["README.md"], r"D\d{2}")
        require(decisions == manifest["decisions"], f"Decision IDs differ: {locale}")
        acceptance = localized[locale]["acceptance.md"]
        cases = rows(acceptance, r"AC\d{2}")
        require(cases == manifest["acceptance_cases"], f"Acceptance IDs differ: {locale}")
        require("NOT_RUN" in acceptance, f"Missing runtime test status: {locale}")
        requirement_ids = rows(acceptance, r"[RTS]\d{2}")
        require(requirement_ids == list(manifest["requirements"]), f"Requirement IDs differ: {locale}")
        for key, expected in manifest["requirements"].items():
            row = re.search(r"^\| " + key + r" \|.*$", acceptance, re.MULTILINE)
            actual_cases = re.findall(r"AC\d{2}", row.group(0)) if row else []
            require(actual_cases == expected, f"Coverage differs: {locale}/{key}")
        for name, body in localized[locale].items():
            other = "en" if locale == "zh-CN" else "zh-CN"
            require(f"../../{other}/design/{name}" in body, f"Missing language link: {locale}/{name}")
            if name != "README.md":
                require("](README.md)" in body, f"Missing design-home link: {locale}/{name}")

    development_pairs = 0
    zh_public = ROOT / 'document/zh-CN'
    en_public = ROOT / 'document/en'
    zh_public_names = {p.relative_to(zh_public).as_posix() for p in zh_public.rglob('*.md')}
    en_public_names = {p.relative_to(en_public).as_posix() for p in en_public.rglob('*.md')}
    require(zh_public_names == en_public_names, 'All public documents must have matching language paths')
    for relative in zh_public_names:
        for locale, other in (('zh-CN', 'en'), ('en', 'zh-CN')):
            path = ROOT / 'document' / locale / relative
            expected = os.path.relpath(ROOT / 'document' / other / relative, path.parent).replace(os.sep, '/')
            require(expected in read(path), f'Missing paired public-document link: {locale}/{relative}')
    zh_development = ROOT / "document/zh-CN/development"
    en_development = ROOT / "document/en/development"
    zh_names = {p.name for p in zh_development.glob("*.md")}
    en_names = {p.name for p in en_development.glob("*.md")}
    require(zh_names == en_names, "Development documents must be paired")
    for name in zh_names:
        zh = read(zh_development / name)
        en = read(en_development / name)
        require(f"../../en/development/{name}" in zh, f"Missing English switch: {name}")
        require(f"../../zh-CN/development/{name}" in en, f"Missing Chinese switch: {name}")
        development_pairs += 1

    table_sets = [set(rows(localized[locale]["data-model.md"], r"ifd_[a-z_]+"))
                  for locale in manifest["locales"]]
    require(table_sets[0] == table_sets[1], "Data model tables differ between languages")
    action_sets = [set(rows(localized[locale]["permissions-and-query.md"], r"[A-Z_]+"))
                   for locale in manifest["locales"]]
    require(action_sets[0] == action_sets[1], "Permission actions differ between languages")
    covered = {case for values in manifest["requirements"].values() for case in values}
    require(covered == set(manifest["acceptance_cases"]), "Unmapped or unknown acceptance case")

    graph = manifest["modules"]
    visited = set()
    active = set()

    def visit(module):
        if module in active:
            ERRORS.append(f"Module dependency cycle at {module}")
            return
        if module in visited:
            return
        if module not in graph:
            ERRORS.append(f"Unknown dependency: {module}")
            return
        active.add(module)
        for dependency in graph[module]:
            visit(dependency)
        active.remove(module)
        visited.add(module)

    require(len(graph) == 9, "Expected nine Maven modules")
    for module in graph:
        visit(module)
        for locale in manifest["locales"]:
            require(module in localized[locale]["architecture.md"], f"Undocumented module: {locale}/{module}")

    result = {
        "status": "FAILED" if ERRORS else "PASSED",
        "scope": "P0 documentation structure and traceability",
        "markdown_files": len(documents),
        "local_links": links,
        "bilingual_pairs": len(manifest["design_documents"]) + development_pairs,
        "decisions": len(manifest["decisions"]),
        "requirements": len(manifest["requirements"]),
        "acceptance_cases": len(manifest["acceptance_cases"]),
        "logical_tables": len(table_sets[0]),
        "module_graph": "acyclic" if not any("dependency" in e for e in ERRORS) else "invalid",
        "application_tests": "NOT_RUN",
        "errors": ERRORS,
    }
    print(json.dumps(result, ensure_ascii=True, indent=2))
    return 1 if ERRORS else 0


if __name__ == "__main__":
    sys.exit(main())
