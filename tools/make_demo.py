#!/usr/bin/env python3
"""Make the demo files for the website and the README from a real report.

  python3 tools/make_demo.py REPORT.json [REPORT.md]

Writes:
  docs/demo/report.json, docs/demo/report.md   the report as it came out of CI
  docs/demo.svg                                MSPT and bots over time (README and site)
  docs/report.html                             the report as a web page

Standard library only.
"""
import html
import json
import os
import shutil
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DOCS = os.path.join(ROOT, "docs")

BG = "#0f1512"
PANEL = "#151d19"
GRID = "#26322c"
TEXT = "#e8efe9"
MUTED = "#9db0a4"
MSPT = "#7fdc6a"
P95 = "#f2c14e"
BOTS = "#5aa9e6"
LIMIT = "#ef6f5e"


def nice_max(value, steps=(10, 20, 25, 50, 60, 75, 100, 150, 200, 250, 500)):
    for s in steps:
        if value <= s:
            return s
    return value


def chart(report, width=880, height=360):
    samples = [s for s in report["samples"] if s["ticks"] > 0]
    left, right, top, bottom = 64, 64, 56, 66
    w = width - left - right
    h = height - top - bottom
    t_max = max(s["t"] for s in samples)
    y_max = nice_max(max(60.0, max(s["msptP95"] for s in samples) * 1.1))
    b_max = nice_max(max(s["bots"] for s in samples) * 1.25 or 10)

    def x(t):
        return left + w * t / t_max

    def y(v):
        return top + h - h * min(v, y_max) / y_max

    def yb(v):
        return top + h - h * v / b_max

    out = [f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {width} {height}" width="{width}" height="{height}" '
           f'role="img" aria-labelledby="t d" font-family="ui-sans-serif, system-ui, -apple-system, Segoe UI, Roboto, sans-serif">',
           f'<title id="t">MSPT and bots over time</title>',
           f'<desc id="d">{html.escape(report["headline"])}</desc>',
           f'<rect width="{width}" height="{height}" rx="14" fill="{BG}"/>']
    server = report["server"]["name"]
    test = report["test"]
    out.append(f'<text x="{left}" y="30" fill="{TEXT}" font-size="17" font-weight="700">'
               f'{html.escape(server)}: {test["botsRequested"]} bots, {html.escape(test["profile"])} profile</text>')
    out.append(f'<text x="{width - right}" y="30" fill="{MUTED}" font-size="13" text-anchor="end">real CI run, one point every 5 s</text>')
    # grid and axes
    for i in range(6):
        v = y_max * i / 5
        yy = y(v)
        out.append(f'<line x1="{left}" y1="{yy:.1f}" x2="{left + w}" y2="{yy:.1f}" stroke="{GRID}" stroke-width="1"/>')
        out.append(f'<text x="{left - 8}" y="{yy + 4:.1f}" fill="{MUTED}" font-size="12" text-anchor="end">{v:g}</text>')
        bv = b_max * i / 5
        out.append(f'<text x="{left + w + 8}" y="{yb(bv) + 4:.1f}" fill="{BOTS}" font-size="12">{bv:g}</text>')
    out.append(f'<text x="{left - 8}" y="{top - 12}" fill="{MUTED}" font-size="12" text-anchor="end">ms</text>')
    out.append(f'<text x="{left + w + 8}" y="{top - 12}" fill="{BOTS}" font-size="12">bots</text>')
    step = 10 if t_max <= 120 else 30 if t_max <= 400 else 60
    t = 0
    while t <= t_max:
        out.append(f'<text x="{x(t):.1f}" y="{top + h + 20}" fill="{MUTED}" font-size="12" text-anchor="middle">{t:g}s</text>')
        t += step
    # baseline shading
    base = [s for s in samples if s["phase"] == "baseline"]
    if base:
        bx = x(max(s["t"] for s in base))
        out.append(f'<rect x="{left}" y="{top}" width="{bx - left:.1f}" height="{h}" fill="#ffffff" opacity="0.035"/>')
        out.append(f'<text x="{left + 6}" y="{top + 16}" fill="{MUTED}" font-size="12">no bots</text>')
    # bots as a step area
    pts = [(left, yb(0))]
    prev_t = 0
    for s in samples:
        pts.append((x(prev_t), yb(s["bots"])))
        pts.append((x(s["t"]), yb(s["bots"])))
        prev_t = s["t"]
    pts.append((x(prev_t), yb(0)))
    out.append(f'<polygon points="{" ".join(f"{a:.1f},{b:.1f}" for a, b in pts)}" fill="{BOTS}" opacity="0.16"/>')
    out.append(f'<polyline points="{" ".join(f"{a:.1f},{b:.1f}" for a, b in pts[1:-1])}" fill="none" stroke="{BOTS}" stroke-width="2" opacity="0.8"/>')
    # 50 ms limit
    out.append(f'<line x1="{left}" y1="{y(50):.1f}" x2="{left + w}" y2="{y(50):.1f}" stroke="{LIMIT}" stroke-width="1.5" stroke-dasharray="6 5"/>')
    out.append(f'<text x="{left + w - 6}" y="{y(50) - 6:.1f}" fill="{LIMIT}" font-size="12" text-anchor="end">50 ms = 20 TPS limit</text>')
    for key, color, width_ in (("msptP95", P95, 2), ("mspt", MSPT, 3)):
        line = " ".join(f"{x(s['t']):.1f},{y(s[key]):.1f}" for s in samples)
        out.append(f'<polyline points="{line}" fill="none" stroke="{color}" stroke-width="{width_}" stroke-linejoin="round" stroke-linecap="round"/>')
    # legend
    lx = left
    ly = height - 14
    for label, color in (("MSPT mean", MSPT), ("MSPT p95", P95), ("bots online", BOTS)):
        out.append(f'<rect x="{lx}" y="{ly - 9}" width="14" height="4" rx="2" fill="{color}"/>')
        out.append(f'<text x="{lx + 20}" y="{ly - 3}" fill="{TEXT}" font-size="12">{label}</text>')
        lx += 130
    out.append("</svg>")
    return "\n".join(out) + "\n"


def table(rows, header, align=None):
    align = align or ["left"] * len(header)
    out = ["<table><thead><tr>" + "".join(f'<th style="text-align:{a}">{html.escape(h)}</th>' for h, a in zip(header, align)) + "</tr></thead><tbody>"]
    for r in rows:
        out.append("<tr>" + "".join(f'<td style="text-align:{a}">{html.escape(str(c))}</td>' for c, a in zip(r, align)) + "</tr>")
    out.append("</tbody></table>")
    return "\n".join(out)


def page(report):
    s = report["summary"]
    t = report["test"]
    srv = report["server"]
    c = report["cleanup"]
    title = f"Sample stress test report: {srv['name']}, {t['botsRequested']} bots"
    rows = [
        ("MSPT, mean", f"{s['baselineMspt']} ms", f"{s['msptMean']} ms"),
        ("MSPT, p95 of the worst window", "", f"{s['msptP95']} ms"),
        ("Slowest tick", "", f"{s['msptMax']} ms"),
        ("TPS", f"{s['baselineTps']}", f"{s['tpsMin']} lowest"),
        ("Most bots online", "", s["peakBots"]),
        ("Loaded chunks, peak", "", s["chunksPeak"]),
        ("Entities, peak", "", s["entitiesPeak"]),
        ("Heap used, peak", "", f"{s['memoryPeakMb']} of {s['memoryMaxMb']} MB"),
        ("New chunks generated", "", s["newChunks"]),
        ("Blocks changed by bots", "", s["blockChanges"]),
        ("Bots waiting for terrain", "", f"{s['waitingShare'] * 100:.1f}%"),
        ("Bot logic, per tick", "", f"{s['overheadMs']} ms"),
    ]
    spark = any(x.get("sparkMspt", -1) >= 0 for x in report["samples"])
    samples = [(f"{x['t']:.0f}s", x["phase"], x["bots"], x["mspt"], x["msptP95"], x["tps"], x["chunks"], x["entities"], x["newChunks"], x["blockChanges"])
               + ((f"{x['sparkMspt']:.2f}" if x["sparkMspt"] >= 0 else "", f"{round(x['sparkCpu'] * 100)}%" if x["sparkCpu"] >= 0 else "") if spark else ())
               for x in report["samples"]]
    sample_header = ["Time", "Phase", "Bots", "MSPT", "p95", "TPS", "Chunks", "Entities", "New chunks", "Blocks"] + (["spark MSPT", "CPU"] if spark else [])
    bots = [(b["name"], b["profile"], b["movedBlocks"], b["deaths"], f"{b['waitingShare'] * 100:.1f}%",
             b["left"] or ("at the end" if b.get("joined") else "did not join")) for b in t.get("bots", [])]
    parts = [(k, f"{v}%") for k, v in report["tickTime"]["parts"].items()]
    plugins = [(k, f"{v}%") for k, v in report["tickTime"]["plugins"].items()]
    mix = ", ".join(f"{v} {k}" for k, v in t.get("profileMix", {}).items())
    hints = "\n".join(f"<li><strong>{html.escape(h['title'] if h['title'][-1:] in '.?!' else h['title'] + '.')}</strong> {html.escape(h['text'])}</li>" for h in report["hints"])
    with open(os.path.join(DOCS, "demo.svg"), encoding="utf-8") as fh:
        svg = fh.read()
    return f"""<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>{html.escape(title)}</title>
<meta name="description" content="A real report from the Minecraft server stress test plugin: {html.escape(report['headline'])}">
<link rel="canonical" href="https://claniel.github.io/minecraft-server-stress-test/report.html">
<meta property="og:type" content="article">
<meta property="og:title" content="{html.escape(title)}">
<meta property="og:description" content="{html.escape(report['headline'])}">
<meta property="og:url" content="https://claniel.github.io/minecraft-server-stress-test/report.html">
<meta property="og:image" content="https://claniel.github.io/minecraft-server-stress-test/social-preview.png">
<meta name="twitter:card" content="summary_large_image">
<link rel="icon" href="favicon.svg" type="image/svg+xml">
<link rel="stylesheet" href="style.css">
</head>
<body>
<header class="bar"><a class="brand" href="./">ServerStressTest</a><nav><a href="./#install">Install</a><a href="./#profiles">Profiles</a><a href="./#safety">Safety</a><a href="https://github.com/Claniel/minecraft-server-stress-test">GitHub</a></nav></header>
<main class="wrap report">
<p class="eyebrow">Sample report</p>
<h1>{html.escape(title)}</h1>
<p class="lead">{html.escape(report['headline'])}</p>
<p class="muted">This is exactly what the plugin wrote at the end of a CI run on a GitHub Actions runner ({srv.get('cpuThreads')} CPU threads, Java {srv.get('javaVersion')}, a fresh world). Your server will show different numbers. Files: <a href="demo/report.md">report.md</a>, <a href="demo/report.json">report.json</a>.</p>
<div class="figure">{svg}</div>
<h2>Test</h2>
{table([
    ("Server", srv["name"]),
    ("Profile", f"{t['profile']} ({mix})"),
    ("Duration", f"{t['duration']}, bots joined over {t['ramp']}, {t['baseline']} without bots first"),
    ("Area", f"world {t['world']}, around {t['centerX']}, {t['centerZ']}, radius {t['radius']} blocks"),
    ("View and simulation distance", f"{srv['viewDistance']} and {srv['simulationDistance']}"),
    ("Bots", f"{t['botsJoined']} joined, {t['botsRefused']} refused, {t['botsLost']} lost"),
    ("Ended", t["endReason"]),
], ["", ""])}
<h2>Summary</h2>
{table(rows, ["Measure", "Without bots", "With bots"], ["left", "right", "right"])}
<h2>Where the tick time went</h2>
<p class="muted">Estimated from {report['tickTime']['samples']} looks at the main thread during ticks (every {report['tickTime']['intervalMs']} ms).</p>
<div class="two">{table(parts, ["Part of the server", "Share"], ["left", "right"])}{table(plugins or [("none", "")], ["Plugin", "Share"], ["left", "right"])}</div>
<h2>Hints</h2>
<ul class="hints">{hints}</ul>
<h2>Every sample</h2>
<div class="scroll">{table(samples, sample_header, ["right", "left"] + ["right"] * (len(sample_header) - 2))}</div>
<h2>Bots</h2>
<div class="scroll">{table(bots, ["Bot", "Profile", "Moved (blocks)", "Deaths", "Waiting for terrain", "Left"], ["left", "left", "right", "right", "right", "left"])}</div>
<h2>Cleanup</h2>
<p>{c.get('botsRemoved')} bots removed, {c.get('filesDeleted')} player files deleted (bots are not saved, so usually 0), {c.get('nameCacheEntries')} name cache entries removed, {c.get('blocksRestored')} blocks restored, {c.get('mobsRemoved')} mobs and {c.get('itemsRemoved')} items removed. Bot files left on disk: {c.get('filesLeft')}.</p>
</main>
<footer class="wrap foot"><p>ServerStressTest is MIT licensed. <a href="https://github.com/Claniel/minecraft-server-stress-test">Source on GitHub</a>. Tuning help: <a href="https://claniel.github.io/minecraft-server-optimization/">Minecraft server optimization guide</a>.</p></footer>
</body>
</html>
"""


def main(argv):
    if len(argv) < 2:
        print(__doc__)
        return 2
    src = argv[1]
    md = argv[2] if len(argv) > 2 else src[:-5] + ".md"
    with open(src, encoding="utf-8") as fh:
        report = json.load(fh)
    os.makedirs(os.path.join(DOCS, "demo"), exist_ok=True)
    shutil.copyfile(src, os.path.join(DOCS, "demo", "report.json"))
    if os.path.exists(md):
        shutil.copyfile(md, os.path.join(DOCS, "demo", "report.md"))
    with open(os.path.join(DOCS, "demo.svg"), "w", encoding="utf-8") as fh:
        fh.write(chart(report))
    with open(os.path.join(DOCS, "report.html"), "w", encoding="utf-8") as fh:
        fh.write(page(report))
    print("wrote docs/demo.svg, docs/report.html, docs/demo/")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
