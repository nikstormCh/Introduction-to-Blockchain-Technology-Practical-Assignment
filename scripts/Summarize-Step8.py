"""Validate the fully crossed experiment and build the report tables and figure."""
import argparse
import json
from collections import Counter, defaultdict
from math import ceil
from pathlib import Path
from statistics import median

from reportlab.graphics import renderSVG
from reportlab.graphics.charts.barcharts import VerticalBarChart
from reportlab.graphics.shapes import Drawing, Rect, String
from reportlab.lib import colors


COUNTS = (1, 3, 8, 32, 128)
SIZES = (256, 1024, 4096)
MODES = ("LOG", "SIGNED", "CHAIN")
SHAPES = [(n, b) for n in COUNTS for b in SIZES]


def read_lines(folder, name):
    with (folder / (name + ".jsonl")).open(encoding="utf-8-sig") as source:
        return [json.loads(line) for line in source]


def require(condition, detail):
    if not condition:
        raise ValueError(detail)


def positions(count):
    return sorted({0, count // 2, count - 1})


def validate(requests, packages, checks):
    """Check individual keys, denominators, missing cells and on-chain fee identities."""
    indexed = {}
    seen_ids, seen_tx = set(), set()
    for r in requests:
        key = (r["messages"], r["messageBytes"], r["repetition"], r["mode"])
        require(key not in indexed and r["id"] not in seen_ids, "Repeated trial or request")
        indexed[key] = r
        seen_ids.add(r["id"])
        require(r["requestNs"] >= max(r["acceptNs"], r["modelNs"]) > 0, "Invalid request timer")
        if r["mode"] == "CHAIN":
            require(r["feeWei"] == r["gasUsed"] * r["effectiveGasPriceWei"], "Fee reconciliation")
            require(r["tx"] not in seen_tx, "Duplicate registration")
            require(0 < r["submissionNs"] <= r["inclusionObservedNs"] <= r["confirmationObservedNs"], "RPC timings")
            seen_tx.add(r["tx"])
        else:
            require("tx" not in r and "feeWei" not in r, "Unexpected anchor fields")
    expected = {(n, b, rep, mode) for n, b in SHAPES for rep in range(-5, 30) for mode in MODES}
    require(set(indexed) == expected, "Incomplete request matrix")

    expected_packages = {(*key, p) for key in expected if key[3] != "LOG" for p in positions(key[0])}
    actual_packages = set()
    for r in packages:
        key = (r["messages"], r["messageBytes"], r["repetition"], r["mode"])
        require(indexed[key]["id"] == r["id"], "Disclosure request mismatch")
        if key[3] == "CHAIN":
            require(r["status"] == "VALID" and r["verifyNs"] > 0, "Unverified original package")
        require(r["proofJsonBytes"] < r["packageBytes"] and r["localNs"] > 0, "Invalid disclosure values")
        actual_packages.add((*key, r["position"]))
    require(actual_packages == expected_packages and len(actual_packages) == len(packages), "Incomplete disclosure matrix")

    expected_cases = {}
    for n, b in SHAPES:
        for p in positions(n):
            names = ["content", "role", "position", "randomValue", "signature", "expectedId", "otherTransaction"]
            if n > 1:
                names.append("proof")
            for name in names + ["missingReference", "unknownTransaction"]:
                case = (indexed[n, b, 0, "CHAIN"]["id"], p, name)
                expected_cases[case] = "ERROR" if name in ("missingReference", "unknownTransaction") else "INVALID"
    require(len(expected_cases) == len(checks), "Unexpected number of negative checks")
    for r in checks:
        require(expected_cases.pop((r["id"], r["position"], r["case"])) == r["expected"] == r["actual"],
                "Unexpected negative result")
    require(not expected_cases, "Unobserved negative cases")


def grouped(rows, *columns):
    result = defaultdict(list)
    for row in rows:
        result[tuple(row[c] for c in columns)].append(row)
    return result


def percentile(values, p):
    values = sorted(values)
    return values[ceil(len(values) * p / 100) - 1]


def ms(rows, name, p=50):
    values = [r[name] for r in rows]
    return (median(values) if p == 50 else percentile(values, p)) / 1e6


def delta(a, b, field):
    costs = {r["repetition"]: r[field] for r in b}
    return median(r[field] - costs[r["repetition"]] for r in a) / 1e6


def table(head, rows):
    return "\n".join("| " + " | ".join(str(x) for x in line) + " |"
                     for line in [head, ["---"] * len(head), *rows])


def fmt(value):
    return f"{value:.2f}"


def span(rows, key):
    values = [r[key] for r in rows]
    low, high = min(values), max(values)
    return str(low) if low == high else f"{low}–{high}"


def figure(groups, output):
    drawing = Drawing(660, 300)
    drawing.add(String(18, 277, "Request duration by message count", fontName="Helvetica-Bold", fontSize=15))
    drawing.add(String(18, 257, "Median milliseconds per request, 1,024 UTF-8 bytes per message", fontSize=10))
    chart = VerticalBarChart()
    chart.x, chart.y, chart.width, chart.height = 53, 56, 575, 162
    chart.data = [[ms(groups[n, 1024, mode], "requestNs") for n in COUNTS] for mode in MODES]
    chart.categoryAxis.categoryNames = [str(n) for n in COUNTS]
    chart.valueAxis.valueMin = 0
    chart.valueAxis.visibleGrid = True
    chart.valueAxis.gridStrokeColor = colors.HexColor("#d9dce1")
    chart.groupSpacing = 11
    palette = ["#9ea9b5", "#517185", "#194960"]
    for i, color in enumerate(palette):
        chart.bars[i].fillColor = colors.HexColor(color)
        chart.bars[i].strokeColor = None
    drawing.add(chart)
    for x, label, colour in zip([55, 205, 405], ["Local log", "Signed receipt", "Signed receipt + blockchain"], palette):
        drawing.add(Rect(x, 233, 12, 9, fillColor=colors.HexColor(colour), strokeColor=None))
        drawing.add(String(x + 17, 233, label, fontSize=10))
    drawing.add(String(290, 22, "Messages per request", fontSize=10))
    renderSVG.drawToFile(drawing, str(output / "request-duration.svg"))


def summarize(raw, output):
    requests, packages, checks = [read_lines(raw, name) for name in ("requests", "disclosures", "checks")]
    validate(requests, packages, checks)
    requests = [r for r in requests if r["repetition"] >= 0]
    packages = [r for r in packages if r["repetition"] >= 0]
    trials = grouped(requests, "messages", "messageBytes", "mode")
    disclosures = grouped(packages, "messages", "messageBytes", "mode", "position")
    latencies, stages, verification, fees, paths = [], [], [], [], []
    for n, b in SHAPES:
        a, s, c = [trials[n, b, mode] for mode in MODES]
        latencies.append([n, b, *(fmt(ms(rows, "requestNs")) for rows in (a, s, c)),
                          fmt(ms(c, "requestNs", 95)), fmt(delta(s, a, "acceptNs")),
                          fmt(delta(c, a, "requestNs")), fmt(delta(c, s, "requestNs"))])
        stages.append([n, b, *(fmt(ms(c, name)) for name in
                               ["commitTreeNs", "signNs", "evidenceStoreNs", "modelNs", "modelBranchNs", "submissionNs"])])
        signed = disclosures[n, b, "SIGNED", n // 2]
        full = disclosures[n, b, "CHAIN", n // 2]
        verification.append([n, b, span(signed, "packageBytes"), span(full, "packageBytes"),
                             span(full, "proofJsonBytes"), fmt(ms(signed, "localNs")), fmt(ms(full, "verifyNs")), fmt(ms(full, "verifyNs", 95))])
        fees.append([n, b, fmt(ms(c, "inclusionObservedNs")), fmt(ms(c, "confirmationObservedNs")),
                     fmt(ms(c, "confirmationObservedNs", 95)), span(c, "gasUsed"),
                     span(c, "effectiveGasPriceWei"), f'{median(r["feeWei"] for r in c) / 1e9:.6f}'])
        for p in positions(n):
            part = disclosures[n, b, "CHAIN", p]
            paths.append([n, b, p, span(part, "siblings"), span(part, "proofJsonBytes"),
                          span(part, "packageBytes"), fmt(ms(part, "verifyNs"))])

    full = [r for r in packages if r["mode"] == "CHAIN"]
    chain = [r for r in requests if r["mode"] == "CHAIN"]
    invalid = sum(r["actual"] == "INVALID" for r in checks)
    unavailable = sum(r["actual"] == "ERROR" for r in checks)
    total = len(full)
    stats = Counter((r["case"], r["actual"]) for r in checks)
    allconfigs = [[ms(trials[n, b, m], "requestNs") for n, b in SHAPES] for m in MODES]
    stats_text = [
        "### Correctness",
        f"All {total:,} unchanged packages from {len(chain)} measured registrations returned VALID. "
        f"The investigator selected distinct first, middle and last positions. The 15 configurations yielded {len(paths)} different size–position combinations. "
        f"The negative trials produced {invalid} INVALID and {unavailable} ERROR results, with zero VALID results. "
        "Each negative case changed one input of an original package from the first measured repetition. "
        "An unavailable reference was counted separately from a contradiction in the evidence.",
        table(["Condition", "Trials", "Observed status"], [["Unchanged confirmed package", total, "VALID"]] +
              [[case, count, status] for (case, status), count in sorted(stats.items())]),
        "### Request latency",
        f"Across configurations, median request duration ranged from {min(allconfigs[0]):.2f} to {max(allconfigs[0]):.2f} ms with a local log, "
        f"from {min(allconfigs[1]):.2f} to {max(allconfigs[1]):.2f} ms with a signed receipt and "
        f"from {min(allconfigs[2]):.2f} to {max(allconfigs[2]):.2f} ms with blockchain registration. "
        "Each row contains 30 measured requests per mode. Δ acceptance (B−A) isolates the added work before the external calls. "
        "The last two columns give median paired differences in complete request duration. "
        "A denotes the local log, B the signed receipt and C the full workflow.",
        table(["Messages", "Bytes/message", "A p50 ms", "B p50 ms", "C p50 ms", "C p95 ms", "Δ acceptance B−A ms",
               "Δ total C−A ms", "Δ total C−B ms"], latencies),
        "![Median request duration at 1,024 bytes per message](request-duration.svg)",
        "### Time spent in individual operations",
        "All entries are median milliseconds in mode C. The model column measures the controlled 10 ms wait plus scheduling. "
        "The model branch includes saving the outcome. The submission branch includes registry checks and saving the reference. "
        "The branches run in parallel.",
        table(["Messages", "Bytes/message", "Commit + tree", "Sign", "Save evidence", "Model", "Model branch", "Submission branch"], stages),
        "### Disclosure size and verification time",
        "Each row describes the middle position (zero-based index ⌊n/2⌋). Size ranges cover the 30 serializations. "
        "The proof column counts the UTF-8 JSON object containing the sibling steps. Signed-only verification covers parsing, signature, request identity and message inclusion. "
        "Full verification adds the receipt hash and read-only registry checks. Local logs have no disclosure package or independent cryptographic verification.",
        table(["Messages", "Bytes/message", "Signed package (bytes)", "Anchored package (bytes)", "Proof (bytes)", "B local p50 ms", "C full p50 ms", "C full p95 ms"], verification),
        "### Blockchain observation and cost",
        "The observer starts as soon as the registration service returns a transaction reference. The clock starts on entry to the registration service. "
        "Inclusion ends at the receipt read. Confirmation ends after the canonical block and depth check. "
        "The fee equals gas used multiplied by the effective gas price. One gwei equals one billion wei. "
        "These quantities apply to the Hardhat network. The two local baselines submit zero transactions.",
        table(["Messages", "Bytes/message", "Inclusion p50 ms", "Confirmation p50 ms", "Confirmation p95 ms", "Gas used",
               "Price (wei/gas)", "Median fee (gwei)"], fees)]
    output.mkdir(parents=True, exist_ok=True)
    (output / "measurements.md").write_text("\n\n".join(stats_text) + "\n", encoding="utf-8")
    (output / "positions.md").write_text("## Disclosure by message position\n\n" +
        table(["Messages", "Bytes/message", "Position", "Sibling hashes", "Proof JSON bytes", "Full package bytes",
               "Full verification p50 ms"], paths) + "\n", encoding="utf-8")
    figure(trials, output)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("raw", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    summarize(args.raw, args.output)
