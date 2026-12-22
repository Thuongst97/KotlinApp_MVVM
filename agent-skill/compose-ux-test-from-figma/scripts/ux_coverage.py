#!/usr/bin/env python3
"""Compute UI / UX / FLOW test coverage against a Figma design.

The numbers in a coverage report must come from this script, never from an estimate.
It needs only the Python 3.9+ standard library.

Usage:
  ux_coverage.py check  <spec-dir>
      Validate the spec: every Figma node and prototype edge is accounted for, every ID
      resolves, every exclusion has a reason. Also analyses the flow graph.

  ux_coverage.py report <spec-dir> [--tests DIR ...] [--results PATH ...] [--env TEXT] [--gate PCT]
      Everything `check` does, plus coverage. Writes coverage.md and coverage.json to <spec-dir>.
      --tests    source folders scanned for @Covers("ID", ...)
      --results  JUnit XML files/folders, or raw `am instrument -r` output (.txt/.log)
      --env      where the results come from, e.g. "AAOS 14 emulator" (printed in the report)
      --gate     exit 3 when verified coverage of P0 items is below PCT

<spec-dir> contains:
  inventory.json      items, exclusions, screens, edges (see templates/inventory.template.json)
  scenarios.json      test scenarios (see templates/scenarios.template.json)
  figma/*.xml         raw get_metadata output, one file per frame

Exit codes: 0 ok, 1 spec is invalid, 2 bad usage, 3 gate not met.
"""
import argparse
import json
import re
import sys
import xml.etree.ElementTree as ET
from collections import defaultdict, deque
from pathlib import Path

TYPES = ("UI", "UX", "FLOW")
PRIORITIES = ("P0", "P1", "P2")
# How an item can be verified. Only "auto" items can be verified by a Compose test.
METHODS = ("auto", "screenshot", "manual", "blocked", "unclear")


# ---------- loading ----------

def load_json(path):
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except FileNotFoundError:
        sys.exit(f"error: {path} not found")
    except json.JSONDecodeError as e:
        sys.exit(f"error: {path} is not valid JSON: {e}")


def figma_nodes(spec):
    """Return {node_id: (name, type, file)} for visible nodes in the raw metadata dumps."""
    nodes, errors = {}, []
    files = sorted((spec / "figma").glob("*.xml"))
    for f in files:
        text = f.read_text(encoding="utf-8")
        text = re.sub(r"<\?xml.*?\?>", "", text)
        try:
            root = ET.fromstring(f"<root>{text}</root>")
        except ET.ParseError as e:
            errors.append(f"figma/{f.name}: not parseable as XML ({e}). Save only the XML part of the output.")
            continue

        def walk(el):
            if el.get("hidden") == "true":
                return  # a hidden layer and its children are not part of the design
            if el.get("id"):
                nodes[el.get("id")] = (el.get("name", ""), el.tag, f.name)
            for child in el:
                walk(child)

        walk(root)
    return nodes, files, errors


def scan_tests(dirs):
    """Return ({"Class.method": {ids}}, [warnings]) from @Covers annotations in Kotlin files."""
    found, warnings = {}, []
    # comments are stripped first, so a commented-out test or annotation does not count
    pattern = re.compile(
        r'@Covers\(([^)]*)\)((?:\s*@[\w.:]+(?:\([^)]*\))?)*)\s*(?:(?:public|internal)\s+)?fun\s+(`[^`]+`|\w+)')
    for d in dirs:
        for f in sorted(Path(d).rglob("*.kt")):
            src = f.read_text(encoding="utf-8")
            src = re.sub(r"/\*.*?\*/", "", src, flags=re.S)
            src = re.sub(r"(?m)(^|\s)//.*$", r"\1", src)
            pkg = re.search(r"^\s*package\s+([\w.]+)", src, re.M)
            classes = [(m.start(), m.group(1)) for m in re.finditer(r"^\s*(?:\w+\s+)*class\s+(\w+)", src, re.M)]
            matches = list(pattern.finditer(src))
            for i, m in enumerate(matches):
                owner = [c for pos, c in classes if pos < m.start()]
                name = m.group(3).strip("`")
                cls = (pkg.group(1) + "." if pkg else "") + (owner[-1] if owner else f.stem)
                key = f"{cls}.{name}"
                head = src[max(0, m.start() - 200):m.start()].rsplit("}", 1)[-1]
                annotations = head + m.group(2)
                if "@Test" not in annotations:
                    warnings.append(f"{key}: has @Covers but no @Test, ignored")
                    continue
                if "@Ignore" in annotations:
                    warnings.append(f"{key}: is @Ignore'd, ignored")
                    continue
                end = src.find("@Test", m.end())
                body = src[m.end(): end if end > 0 else len(src)]
                if not re.search(r"\b(assert\w*|check\w*|fail|verify\w*)\s*[({<]", body):
                    warnings.append(f"{key}: contains no assertion, ignored")
                    continue
                ids = set(re.findall(r'"([^"]+)"', m.group(1)))
                found[key] = ids
    return found, warnings


def read_results(paths):
    """Return {"Class.method": "pass"|"fail"|"skip"}. A failure in any run wins over a pass."""
    rank = {"skip": 0, "pass": 1, "fail": 2}
    out, warnings = {}, []

    def put(key, status):
        key = re.sub(r"\[.*\]$", "", key)  # parameterized runs: name[0], name[1]
        if key not in out or rank[status] > rank[out[key]]:
            out[key] = status

    files = []
    for p in map(Path, paths):
        if p.is_dir():
            files += [f for f in sorted(p.rglob("*")) if f.suffix in (".xml", ".txt", ".log")]
        elif p.exists():
            files.append(p)
        else:
            warnings.append(f"results path not found: {p}")
    for f in files:
        if f.suffix == ".xml":
            try:
                root = ET.parse(f).getroot()
            except ET.ParseError:
                warnings.append(f"{f}: not parseable, skipped")
                continue
            for case in root.iter("testcase"):
                status = "pass"
                if case.find("failure") is not None or case.find("error") is not None:
                    status = "fail"
                elif case.find("skipped") is not None:
                    status = "skip"
                put(f"{case.get('classname')}.{case.get('name')}", status)
        else:
            fields = {}
            for line in f.read_text(encoding="utf-8", errors="replace").splitlines():
                m = re.match(r"INSTRUMENTATION_STATUS: (class|test)=(.*)", line.strip())
                if m:
                    fields[m.group(1)] = m.group(2)
                m = re.match(r"INSTRUMENTATION_STATUS_CODE: (-?\d+)", line.strip())
                if m and "class" in fields and "test" in fields:
                    code = int(m.group(1))
                    if code != 1:  # 1 = test started
                        status = {0: "pass", -1: "fail", -2: "fail"}.get(code, "skip")
                        put(f"{fields['class']}.{fields['test']}", status)
    return out, warnings


# ---------- validation ----------

def validate(inv, scen, nodes, files):
    errors, warnings = [], []
    items = inv.get("items", [])
    ids = [i.get("id") for i in items]
    for dup in sorted({i for i in ids if ids.count(i) > 1}):
        errors.append(f"duplicate item id {dup}")
    for i in items:
        iid = i.get("id", "<no id>")
        if i.get("type") not in TYPES:
            errors.append(f"{iid}: type must be one of {TYPES}")
        if i.get("priority") not in PRIORITIES:
            errors.append(f"{iid}: priority must be one of {PRIORITIES}")
        if i.get("method") not in METHODS:
            errors.append(f"{iid}: method must be one of {METHODS}")
        elif i["method"] != "auto" and not i.get("reason"):
            errors.append(f"{iid}: method '{i['method']}' needs a reason")
        for field in ("title", "expected", "source"):
            if not i.get(field):
                errors.append(f"{iid}: missing '{field}'")
        man = i.get("manual_result")
        if man and not all(man.get(k) for k in ("status", "by", "date", "evidence")):
            errors.append(f"{iid}: manual_result needs status, by, date and evidence")
        if man and man.get("status") not in ("pass", "fail"):
            errors.append(f"{iid}: manual_result.status must be pass or fail")
        if man and i.get("method") == "auto":
            errors.append(f"{iid}: an 'auto' item cannot carry a manual_result")

    # Node reconciliation: this is what makes the denominator trustworthy.
    used = {n for i in items for n in i.get("figma_nodes", [])}
    excluded = {}
    for e in inv.get("excluded_nodes", []):
        if not e.get("reason"):
            errors.append(f"excluded node {e.get('id')}: needs a reason")
        excluded[e.get("id")] = e.get("reason")
    if not files:
        warnings.append("no figma/*.xml: node reconciliation was NOT possible, so completeness is unproven")
    else:
        for n in sorted(set(nodes) - used - set(excluded)):
            name, tag, f = nodes[n]
            errors.append(f"Figma node {n} <{tag}> \"{name}\" ({f}) is neither used by an item nor excluded")
        for n in sorted((used | set(excluded)) - set(nodes)):
            errors.append(f"node {n} is referenced but not in figma/*.xml (stale ID or missing dump)")
        for n in sorted(used & set(excluded)):
            errors.append(f"node {n} is both used and excluded")

    # Edges: every prototype connection must be a FLOW item.
    edges = inv.get("edges", [])
    reported = inv.get("figma", {}).get("interaction_count")
    if reported is None:
        warnings.append("figma.interaction_count is not set: edge completeness is unproven")
    elif reported != sum(1 for e in edges if e.get("origin") == "figma"):
        errors.append(f"Figma reports {reported} interactions but "
                      f"{sum(1 for e in edges if e.get('origin') == 'figma')} edges have origin 'figma'")
    screens = {s["id"] for s in inv.get("screens", [])}
    flow_ids = {i["id"] for i in items if i.get("type") == "FLOW"}
    for e in edges:
        if e.get("item") not in flow_ids:
            errors.append(f"edge {e.get('id')}: item {e.get('item')} is not a FLOW item")
        for end in ("from", "to"):
            if e.get(end) not in screens:
                errors.append(f"edge {e.get('id')}: unknown screen {e.get(end)}")

    # Scenarios
    known, sids = set(ids), [s.get("id") for s in scen]
    for dup in sorted({s for s in sids if sids.count(s) > 1}):
        errors.append(f"duplicate scenario id {dup}")
    for s in scen:
        for field in ("title", "given", "when", "then"):
            if not s.get(field):
                errors.append(f"{s.get('id')}: missing '{field}'")
        if not s.get("covers"):
            errors.append(f"{s.get('id')}: covers no item")
        for c in s.get("covers", []):
            if c not in known:
                errors.append(f"{s.get('id')}: covers unknown item {c}")
    return errors, warnings


def analyse_flow(inv):
    screens = [s["id"] for s in inv.get("screens", [])]
    start = [s["id"] for s in inv.get("screens", []) if s.get("start")]
    out = defaultdict(set)
    for e in inv.get("edges", []):
        out[e["from"]].add(e["to"])
    dist = {s: 0 for s in start}
    queue = deque(start)
    while queue:
        a = queue.popleft()
        for b in out[a]:
            if b not in dist:
                dist[b] = dist[a] + 1
                queue.append(b)
    return {
        "start": start,
        "unreachable": [s for s in screens if s not in dist] if start else [],
        "dead_ends": [s for s in screens if not (out[s] - {s})] if len(screens) > 1 else [],
        "max_depth": max(dist.values(), default=0),
    }


# ---------- coverage ----------

def item_status(item, planned, tests_by_item, results):
    method = item["method"]
    if method != "auto":
        man = item.get("manual_result")
        if man:
            return "VERIFIED (manual)" if man["status"] == "pass" else "FAILING"
        return {"screenshot": "NEEDS SCREENSHOT", "manual": "NEEDS MANUAL CHECK",
                "blocked": "BLOCKED", "unclear": "UNCLEAR"}[method]
    tests = tests_by_item.get(item["id"], [])
    if tests:
        states = [results.get(t) for t in tests]
        if "fail" in states:
            return "FAILING"
        if all(s == "pass" for s in states):
            return "VERIFIED"
        return "WRITTEN, NOT RUN"
    return "PLANNED" if item["id"] in planned else "GAP"


def pct(n, d):
    return f"{n}/{d} ({100 * n / d:.1f}%)" if d else "n/a"


def md(text):
    return str(text).replace("|", "\\|").replace("\n", " ")


def build_report(inv, scen, nodes, files, errors, warnings, tests, results, env):
    items = inv["items"]
    planned = {c for s in scen for c in s.get("covers", [])}
    by_item = defaultdict(list)
    for t, ids in tests.items():
        for i in ids:
            by_item[i].append(t)
    status = {i["id"]: item_status(i, planned, by_item, results) for i in items}
    executed = {"VERIFIED", "VERIFIED (manual)", "FAILING"}

    def row(group):
        n = len(group)
        auto = [i for i in group if i["method"] == "auto"]
        return {
            "total": n,
            "automatable": len(auto),
            "planned": sum(i["id"] in planned for i in auto),
            "written": sum(bool(by_item.get(i["id"])) for i in auto),
            "executed": sum(status[i["id"]] in executed for i in group),
            "verified_auto": sum(status[i["id"]] == "VERIFIED" for i in group),
            "verified_manual": sum(status[i["id"]] == "VERIFIED (manual)" for i in group),
            "failing": sum(status[i["id"]] == "FAILING" for i in group),
        }

    summary = {t: row([i for i in items if i["type"] == t]) for t in TYPES}
    summary["ALL"] = row(items)
    by_priority = {p: row([i for i in items if i["priority"] == p]) for p in PRIORITIES}
    flow = analyse_flow(inv)

    fig = inv.get("figma", {})
    L = [f"# Coverage report: {inv.get('feature', '?')}", "",
         "> Generated by `ux_coverage.py`. Do not edit by hand: change the spec or the tests and run it again.", ""]
    if inv.get("synthetic"):
        L += [f"> **Synthetic data.** {inv['synthetic']}", ""]
    L += [f"- Figma: {fig.get('url', 'not recorded')} (version: {fig.get('version', 'not recorded')}, read {fig.get('read_on', '?')})",
          f"- Spec check: **{'FAILED, the numbers below are not trustworthy' if errors else 'passed'}** "
          f"({len(errors)} errors, {len(warnings)} warnings)",
          f"- Test results: {f'{len(results)} test(s), {sum(t in results for t in tests)} of them linked with @Covers, run on: {env or "**not stated**"}' if results else '**none: nothing has been run**'}", "",
          "## 1. Is the design fully inventoried?", ""]
    used = {n for i in items for n in i.get("figma_nodes", [])}
    exc = {e["id"] for e in inv.get("excluded_nodes", [])}
    if files:
        L += ["| Figma nodes | Count |", "|---|---|",
              f"| Visible nodes in {len(files)} frame dump(s) | {len(nodes)} |",
              f"| Used by at least one item | {len(used & set(nodes))} |",
              f"| Excluded with a reason | {len(exc & set(nodes))} |",
              f"| **Unaccounted for** | **{len(set(nodes) - used - exc)}** |"]
    else:
        L += ["No raw Figma dump was saved, so completeness **cannot be proven**."]
    figma_edges = [e for e in inv.get("edges", []) if e.get("origin") == "figma"]
    L += ["", f"Prototype interactions: Figma reports {fig.get('interaction_count', 'unknown')}, "
          f"inventoried {len(figma_edges)}. Edges added from requirements or source: "
          f"{len(inv.get('edges', [])) - len(figma_edges)}.", "",
          "## 2. Coverage", "",
          "Each percentage is out of **all** items of that type, including those a Compose test cannot check.", "",
          "| Type | Items | Automatable | Planned | Written | Executed | Verified by test | Verified manually | Failing |",
          "|---|---|---|---|---|---|---|---|---|"]

    def cells(r):
        n = r["total"]
        return (f"{n} | {pct(r['automatable'], n)} | {pct(r['planned'], n)} | {pct(r['written'], n)} | "
                f"{pct(r['executed'], n)} | **{pct(r['verified_auto'], n)}** | {pct(r['verified_manual'], n)} | {r['failing']}")

    for t in TYPES + ("ALL",):
        L.append(f"| {t} | {cells(summary[t])} |")
    L += ["", "By priority:", "",
          "| Priority | Items | Automatable | Planned | Written | Executed | Verified by test | Verified manually | Failing |",
          "|---|---|---|---|---|---|---|---|---|"]
    for p in PRIORITIES:
        L.append(f"| {p} | {cells(by_priority[p])} |")

    L += ["", "## 3. Flow graph", ""]
    edge_ok = [e for e in inv.get("edges", []) if status.get(e["item"], "").startswith("VERIFIED")]
    seen = {x for e in edge_ok for x in (e["from"], e["to"])}
    L += [f"- Screens/states: {len(inv.get('screens', []))}, on a verified edge: {pct(len(seen), len(inv.get('screens', [])))}",
          f"- Edges: {len(inv.get('edges', []))}, verified: {pct(len(edge_ok), len(inv.get('edges', [])))}",
          f"- Start: {', '.join(flow['start']) or '**not set**'}; deepest screen is {flow['max_depth']} step(s) away",
          f"- Unreachable from start: {', '.join(flow['unreachable']) or 'none'}",
          f"- Dead ends (no way out): {', '.join(flow['dead_ends']) or 'none'}"]

    def table(title, group, extra):
        out = ["", title, ""]
        if not group:
            return out + ["None."]
        out += ["| ID | Type | Pri | Item | Expected (design) | " + extra[0] + " |", "|---|---|---|---|---|---|"]
        for i in group:
            out.append(f"| {i['id']} | {i['type']} | {i['priority']} | {md(i['title'])} | {md(i['expected'])} | {md(extra[1](i))} |")
        return out

    sel = lambda *st: [i for i in items if status[i["id"]] in st]
    short = lambda t: ".".join(t.rsplit(".", 2)[-2:])
    tests_of = lambda i: ", ".join(f"`{short(t)}`" for t in sorted(by_item.get(i["id"], [])))
    L += table("## 4. Failing: triage each one", sel("FAILING"),
               ("Evidence", lambda i: tests_of(i) or i.get("manual_result", {}).get("evidence", "")))
    L += table("## 5. Covered and verified", sel("VERIFIED", "VERIFIED (manual)"),
               ("Evidence", lambda i: tests_of(i) or f"{i['manual_result']['by']}, {i['manual_result']['date']}: {i['manual_result']['evidence']}"))
    if sel("FAILING"):
        L += ["", "A failing test marks **every** item it covers, because it stops at the first broken assertion. "
              "Read the failure message to find the item that is really wrong."]
    pending = sel("WRITTEN, NOT RUN", "PLANNED", "GAP")
    L += table("## 6. Automatable but not verified yet", pending, ("State", lambda i: status[i["id"]]))
    L += table("## 7. Not covered by Compose tests", sel("NEEDS SCREENSHOT", "NEEDS MANUAL CHECK", "BLOCKED", "UNCLEAR"),
               ("Why, and what is needed", lambda i: f"{status[i['id']]}: {i['reason']}"))
    L += ["", "## 8. Scenarios", "", "| Scenario | Level | Title | Given | When | Then | Covers |",
          "|---|---|---|---|---|---|---|"]
    for s in scen:
        L.append(f"| {s['id']} | {s.get('level', '')} | {md(s['title'])} | {md(s['given'])} | {md(s['when'])} | {md(s['then'])} | "
                 + ", ".join(f"{c} ({status.get(c, '?')})" for c in s["covers"]) + " |")
    if errors or warnings:
        L += ["", "## 9. Spec problems", ""]
        L += [f"- ERROR: {md(e)}" for e in errors] + [f"- warning: {md(w)}" for w in warnings]
    data = {"feature": inv.get("feature"), "spec_valid": not errors, "summary": summary,
            "by_priority": by_priority, "flow": flow, "status": status,
            "errors": errors, "warnings": warnings}
    return "\n".join(L) + "\n", data


# ---------- main ----------

def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("command", choices=("check", "report"))
    ap.add_argument("spec_dir", type=Path)
    ap.add_argument("--tests", nargs="*", default=[])
    ap.add_argument("--results", nargs="*", default=[])
    ap.add_argument("--env")
    ap.add_argument("--gate", type=float)
    a = ap.parse_args()

    inv = load_json(a.spec_dir / "inventory.json")
    scen_path = a.spec_dir / "scenarios.json"
    scen = load_json(scen_path).get("scenarios", []) if scen_path.exists() else []
    nodes, files, parse_errors = figma_nodes(a.spec_dir)
    errors, warnings = validate(inv, scen, nodes, files)
    errors = parse_errors + errors
    flow = analyse_flow(inv) if not any("unknown screen" in e for e in errors) else None

    tests, results = {}, {}
    if a.command == "report":
        for d in a.tests:
            if not Path(d).is_dir():
                errors.append(f"--tests folder not found: {d}")
        tests, w = scan_tests(a.tests)
        warnings += w
        results, w = read_results(a.results)
        warnings += w
        if results and not a.env:
            warnings.append("--env not given: the report does not say where the tests were run")
        sources = [f.stat().st_mtime for d in a.tests for f in Path(d).rglob("*.kt")]
        reports = [f.stat().st_mtime for p in map(Path, a.results)
                   for f in (p.rglob("*") if p.is_dir() else [p]) if f.is_file()]
        if sources and reports and max(sources) > min(reports):
            warnings.append("some results are older than the newest test source: run the tests again")
        by_id = {i["id"]: i for i in inv["items"] if "id" in i}
        for t, ids in sorted(tests.items()):
            for i in sorted(ids):
                if i not in by_id:
                    errors.append(f"{t}: @Covers unknown item {i}")
                elif by_id[i].get("method") != "auto":
                    errors.append(f"{t}: covers {i}, whose method is '{by_id[i].get('method')}'. Fix one of them.")

    print(f"items: {len(inv.get('items', []))}  figma nodes: {len(nodes)}  edges: {len(inv.get('edges', []))}  "
          f"scenarios: {len(scen)}")
    if flow:
        print(f"flow: depth {flow['max_depth']}, unreachable {flow['unreachable'] or 'none'}, "
              f"dead ends {flow['dead_ends'] or 'none'}")
    for e in errors:
        print(f"ERROR   {e}")
    for w in warnings:
        print(f"warning {w}")

    structural = any(s in e for e in errors for s in ("must be one of", "missing '", "unknown screen", "duplicate", "covers no item"))
    if a.command == "check" or structural:
        print("spec check: " + ("FAILED" if errors else "passed"))
        return 1 if errors else 0

    text, data = build_report(inv, scen, nodes, files, errors, warnings, tests, results, a.env)
    (a.spec_dir / "coverage.md").write_text(text, encoding="utf-8")
    (a.spec_dir / "coverage.json").write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    for t in TYPES + ("ALL",):
        r = data["summary"][t]
        print(f"{t:5} items {r['total']:3}  automatable {pct(r['automatable'], r['total']):>16}  "
              f"written {pct(r['written'], r['total']):>16}  verified {pct(r['verified_auto'], r['total']):>16}  "
              f"failing {r['failing']}")
    print(f"wrote {a.spec_dir / 'coverage.md'}")
    if errors:
        return 1
    if a.gate is not None:
        r = data["by_priority"]["P0"]
        got = 100 * (r["verified_auto"] + r["verified_manual"]) / r["total"] if r["total"] else 0
        if got < a.gate:
            print(f"GATE NOT MET: verified P0 coverage {got:.1f}% < {a.gate}%")
            return 3
    return 0


if __name__ == "__main__":
    sys.exit(main())
