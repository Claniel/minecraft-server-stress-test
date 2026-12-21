#!/usr/bin/env python3
"""Integration test: a real server, the plugin and real bots.

Starts the server in SERVER_DIR (server.jar and plugins/ already in place),
then checks, with the server's own console and the network protocols that
server list websites use:

  1. the plugin starts (or, on Folia, refuses cleanly)
  2. /stresstest start 20 mixed 60s: bots join, move and load chunks
  3. the server list ping and the query protocol show 0 players the whole time
  4. a save during the test writes no bot player files
  5. the test ends by itself and writes a JSON and a Markdown report
  6. the cleanup leaves no bot files and no bot names in usercache.json
  7. /stresstest stop in the middle of a second test works the same way
  8. the bot limit and the bot name format cannot be bypassed

Results go to OUT_DIR: the reports, a summary and the console log, with
paths and machine details of the runner removed.

  python3 run_test.py SERVER_DIR OUT_DIR [--expect-folia-refusal]
"""
import argparse
import json
import os
import queue
import re
import shutil
import socket
import subprocess
import sys
import threading
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import mc_probe  # noqa: E402

PORT = 25565
ANSI = re.compile(r"\x1b\[[0-9;]*[A-Za-z]")
STATUS = re.compile(r"status running=(\w+)(.*)")


class Server:
    def __init__(self, folder, memory="3G"):
        self.folder = folder
        self.lines = []
        self.queue = queue.Queue()
        flags = []
        meta = os.path.join(folder, "server-meta.json")
        if os.path.exists(meta):
            with open(meta, encoding="utf-8") as fh:
                flags = json.load(fh).get("jvm_flags") or []
        cmd = ["java", f"-Xms{memory}", f"-Xmx{memory}", *flags, "-jar", "server.jar", "--nogui"]
        self.proc = subprocess.Popen(cmd, cwd=folder, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                     stderr=subprocess.STDOUT, text=True, encoding="utf-8", errors="replace", bufsize=1)
        threading.Thread(target=self._read, daemon=True).start()

    def _read(self):
        for raw in self.proc.stdout:
            line = ANSI.sub("", raw.rstrip("\n"))
            self.lines.append(line)
            self.queue.put(line)
            print(line, flush=True)
        self.queue.put(None)

    def send(self, command):
        print(f">>> {command}", flush=True)
        self.proc.stdin.write(command + "\n")
        self.proc.stdin.flush()

    def wait_for(self, pattern, timeout, start=0):
        """Wait until a line from index START matches. Returns the match."""
        rx = re.compile(pattern)
        deadline = time.time() + timeout
        seen = start
        while time.time() < deadline:
            while seen < len(self.lines):
                m = rx.search(self.lines[seen])
                seen += 1
                if m:
                    return m
            if self.proc.poll() is not None and seen >= len(self.lines):
                raise AssertionError(f"server exited while waiting for {pattern!r}")
            time.sleep(0.2)
        raise AssertionError(f"timed out after {timeout}s waiting for {pattern!r}")

    def ask(self, command, pattern, timeout=20):
        start = len(self.lines)
        self.send(command)
        return self.wait_for(pattern, timeout, start)

    def stop(self, timeout=120):
        if self.proc.poll() is None:
            self.send("stop")
            try:
                self.proc.wait(timeout)
            except subprocess.TimeoutExpired:
                self.proc.kill()
                raise AssertionError("server did not stop in time")


def check(condition, message):
    if not condition:
        raise AssertionError(message)
    print(f"ok: {message}", flush=True)


def write_properties(folder):
    props = {
        "online-mode": "false",
        "server-ip": "127.0.0.1",
        "server-port": str(PORT),
        "enable-query": "true",
        "query.port": str(PORT),
        "level-seed": "20260101",
        "spawn-protection": "0",
        "max-players": "20",
        "view-distance": "10",
        "simulation-distance": "10",
        "motd": "Stress test CI",
    }
    path = os.path.join(folder, "server.properties")
    existing = {}
    if os.path.exists(path):
        with open(path, encoding="utf-8") as fh:
            for line in fh:
                if "=" in line and not line.startswith("#"):
                    k, v = line.rstrip("\n").split("=", 1)
                    existing[k] = v
    existing.update(props)
    with open(path, "w", encoding="utf-8") as fh:
        for k, v in existing.items():
            fh.write(f"{k}={v}\n")


def status(server):
    m = server.ask("stresstest status", r"status running=(\w+)(.*)")
    values = {"running": m.group(1)}
    for part in m.group(2).split():
        if "=" in part:
            k, v = part.split("=", 1)
            values[k] = int(v) if v.lstrip("-").isdigit() else v
    return values


def public_view():
    """What a server list site sees: (ping online, ping sample names, query numplayers, query names)."""
    status_json = mc_probe.ping(PORT)
    players = status_json.get("players", {})
    sample = [p.get("name", "") for p in players.get("sample", []) or []]
    values, names = mc_probe.query(PORT)
    return players.get("online"), sample, int(values.get("numplayers", "-1")), names


def check_public_view(label):
    online, sample, numplayers, names = public_view()
    check(online == 0, f"{label}: server list ping shows {online} players (expected 0)")
    check(not any(n.startswith("Bot_") for n in sample), f"{label}: no bot in the ping sample {sample}")
    check(numplayers == 0, f"{label}: query shows {numplayers} players (expected 0)")
    check(not any(n.startswith("Bot_") for n in names), f"{label}: no bot in the query player list")
    return online, numplayers


def bot_files(folder, ids):
    """Files anywhere in the server folder named after a bot id (reports excluded)."""
    found = []
    skip = {"libraries", "versions", "cache", "logs", "reports", "bundler"}
    for root, dirs, files in os.walk(folder):
        dirs[:] = [d for d in dirs if d not in skip]
        for f in files:
            if any(f.startswith(i) for i in ids):
                found.append(os.path.relpath(os.path.join(root, f), folder))
    return found


def usercache_bots(folder):
    path = os.path.join(folder, "usercache.json")
    if not os.path.exists(path):
        return []
    with open(path, encoding="utf-8") as fh:
        try:
            entries = json.load(fh)
        except json.JSONDecodeError:
            return []
    return [e.get("name") for e in entries if str(e.get("name", "")).startswith("Bot_")]


def pending_ids(folder):
    path = os.path.join(folder, "plugins", "ServerStressTest", "pending-cleanup.txt")
    if not os.path.exists(path):
        return []
    with open(path, encoding="utf-8") as fh:
        return [line.split()[0] for line in fh if line.strip() and not line.startswith("#")]


def read_report(folder, rel):
    with open(os.path.join(folder, rel), encoding="utf-8") as fh:
        return json.load(fh)


def wait_report(server, start, timeout=60):
    m = server.wait_for(r"report written: (plugins/\S+\.json)", timeout, start)
    return m.group(1)


def scrub(text, folder):
    """Remove runner paths and machine details from a log."""
    for path in sorted({os.path.abspath(folder), os.path.realpath(folder), os.getcwd(), os.path.expanduser("~")}, key=len, reverse=True):
        if path and path != "/":
            text = text.replace(path, "<dir>")
    host = socket.gethostname()
    if host:
        text = text.replace(host, "<host>")
    text = re.sub(r"\bon (Linux|Windows|Mac OS X) [^\s)]+( \([^)]*\))?", r"on \1", text)
    text = re.sub(r"/home/[A-Za-z0-9_.-]+", "<home>", text)
    text = re.sub(r"\b(\d{1,3}\.){3}\d{1,3}\b", lambda m: m.group(0) if m.group(0).startswith("127.") or m.group(0) == "0.0.0.0" else "<ip>", text)
    return text


def run(folder, out, expect_folia, expect_spark=False):
    os.makedirs(out, exist_ok=True)
    with open(os.path.join(folder, "eula.txt"), "w", encoding="utf-8") as fh:
        fh.write("eula=true\n")  # CI test server only
    write_properties(folder)
    summary = {}
    server = Server(folder)
    try:
        server.wait_for(r"Done \(", 600)
        if expect_folia:
            check(any("does not run on Folia" in line for line in server.lines), "Folia: the plugin explains why it does not run")
            m = server.ask("stresstest status", r"(Unknown or incomplete command|Unknown command|status running)", 20)
            check("status running" not in m.group(0), "Folia: the command is not there")
            summary["folia"] = "refused cleanly"
            return summary

        check(any("[ServerStressTest] Ready." in line for line in server.lines), "the plugin started")
        check_public_view("before the test")

        # Limits that cannot be bypassed.
        server.ask("stresstest start 150 idle 30s", r"The limit is 100 bots")
        server.ask("stresstest start 501 idle 30s", r"(must not be more than 500|Invalid integer|Incorrect argument|than 500)")
        print("ok: the bot limit is enforced", flush=True)

        # Test 1: 20 bots, mixed, 60 seconds, ends by itself.
        start = len(server.lines)
        server.send("stresstest start 20 mixed 60s")
        server.wait_for(r"Stress test started: 20 bots", 30, start)
        check(any("Stress test started: 20 bots" in l for l in server.lines[start:]), "warning printed to the console at the start")
        peak = 0
        moving = 0
        checked_list = False
        ping_checks = 0
        deadline = time.time() + 120
        while time.time() < deadline:
            time.sleep(5)
            s = status(server)
            if s["running"] != "true":
                break
            peak = max(peak, s.get("online", 0))
            moving = max(moving, s.get("moving", 0))
            check_public_view(f"during the test ({s.get('online')} bots online)")
            ping_checks += 1
            if s.get("online", 0) >= 20 and not checked_list:
                m = server.ask("list", r"There are (\d+) of a max of (\d+) players online")
                check(int(m.group(1)) >= 20, f"the server itself counts {m.group(1)} players (the bots are real players)")
                checked_list = True
        check(peak == 20, f"all 20 bots were online (peak {peak})")
        check(checked_list, "the bots were in the server's player list")
        check(ping_checks >= 5, f"checked the public view {ping_checks} times while bots were online")
        report1 = wait_report(server, start, 90)
        data = read_report(folder, report1)
        ids = [b["id"] for b in data["test"]["bots"]]
        check(len(ids) == 20, "the report lists 20 bots")
        check(data["test"]["endReason"] == "time is up", "the test ended by itself after 60s")
        check(data["test"]["botsJoined"] == 20, "20 bots joined")
        check(data["summary"]["peakBots"] == 20, "the report saw 20 bots")
        moved = [b["movedBlocks"] for b in data["test"]["bots"]]
        movers = sum(1 for d in moved if d > 2)
        check(movers >= 10, f"{movers} of 20 bots moved more than 2 blocks")
        check(sum(moved) > 300, f"bots moved {sum(moved):.0f} blocks in total")
        bot_samples = [s for s in data["samples"] if s["phase"] == "bots"]
        base_samples = [s for s in data["samples"] if s["phase"] == "baseline"]
        check(len(base_samples) >= 1 and len(bot_samples) >= 8, f"{len(base_samples)} baseline and {len(bot_samples)} bot samples")
        chunks_before = max(s["chunks"] for s in base_samples)
        chunks_peak = max(s["chunks"] for s in bot_samples)
        new_chunks = data["test"]["totalNewChunks"]
        check(chunks_peak > chunks_before, f"bots loaded chunks: {chunks_before} before, {chunks_peak} at the peak")
        check(new_chunks > 0, f"bots made the server generate {new_chunks} new chunks")
        check(data["cleanup"]["filesLeft"] == 0, "the cleanup found no bot files left")
        check(data["cleanup"]["botsRemoved"] == 20, "the cleanup removed 20 bots")
        check(os.path.exists(os.path.join(folder, report1[:-5] + ".md")), "the Markdown report was written")
        if expect_spark:
            check(data["server"]["spark"] is True, "the report found spark")
            spark_values = [s["sparkMspt"] for s in bot_samples if s["sparkMspt"] >= 0]
            check(len(spark_values) >= len(bot_samples) // 2, f"spark numbers in {len(spark_values)} of {len(bot_samples)} samples")
        time.sleep(3)
        left = bot_files(folder, ids)
        check(not left, f"no bot files on disk after the test {left}")
        check(not usercache_bots(folder), "no bot names in usercache.json")
        m = server.ask("list", r"There are (\d+) of a max")
        check(m.group(1) == "0", "no bots online after the test")
        check_public_view("after the test")
        summary["test1"] = {
            "report": os.path.basename(report1),
            "server": data["server"]["name"],
            "spark": data["server"]["spark"],
            "headline": data["headline"],
            "peakBots": peak,
            "movers": movers,
            "movedBlocks": round(sum(moved)),
            "chunksBefore": chunks_before,
            "chunksPeak": chunks_peak,
            "newChunks": new_chunks,
            "baselineMspt": data["summary"]["baselineMspt"],
            "msptMean": data["summary"]["msptMean"],
            "msptP95": data["summary"]["msptP95"],
            "tpsMin": data["summary"]["tpsMin"],
            "publicViewChecks": ping_checks,
        }
        shutil.copy(os.path.join(folder, report1), out)
        shutil.copy(os.path.join(folder, report1[:-5] + ".md"), out)

        # Test 2: stop in the middle.
        start = len(server.lines)
        server.send("stresstest start 10 explore 120s baseline=0")
        server.wait_for(r"Stress test started: 10 bots", 30, start)
        deadline = time.time() + 60
        online = 0
        while time.time() < deadline:
            time.sleep(3)
            online = status(server).get("online", 0)
            check_public_view(f"second test ({online} bots online)")
            if online >= 10:
                break
        check(online == 10, "10 bots online in the second test")
        # A full save while bots are online must not write any bot player data.
        # (Done in the second test, so the stall of a flushed save is not in the sample report.)
        running_ids = pending_ids(folder)
        check(len(running_ids) == 10, "the plugin keeps the bot ids on disk until the cleanup is done")
        server.ask("save-all flush", r"Saved the game", 120)
        time.sleep(2)
        found = bot_files(folder, running_ids)
        check(not found, f"save-all with bots online wrote no bot files {found}")
        time.sleep(3)
        stopped_at = time.time()
        server.ask("stresstest stop", r"Stopping the test")
        report2 = wait_report(server, start, 60)
        took = time.time() - stopped_at
        data2 = read_report(folder, report2)
        ids2 = [b["id"] for b in data2["test"]["bots"]]
        check(data2["test"]["endReason"] == "stopped by command", "the second test was stopped by the command")
        check(data2["cleanup"]["botsRemoved"] == 10, "the stop removed 10 bots")
        check(took < 20, f"stop to report took {took:.1f}s")
        check(not bot_files(folder, ids2), "no bot files after the stop")
        m = server.ask("list", r"There are (\d+) of a max")
        check(m.group(1) == "0", "no bots online after the stop")
        s = status(server)
        check(s["running"] == "false", "no test running after the stop")
        check_public_view("after the stop")
        summary["test2"] = {"report": os.path.basename(report2), "stopToReportSeconds": round(took, 1),
                            "peakBots": data2["summary"]["peakBots"]}

        # The server corrects a bot now and then (knockback, a jump into a wall), but a
        # stream of corrections means the bots fight the movement checks.
        corrected = sum(1 for line in server.lines if "Bot_" in line and "moved too quickly" in line)
        summary["movedTooQuicklyWarnings"] = corrected
        check(corrected <= 10, f"bots rarely move too quickly for the server ({corrected} warnings)")

        server.stop()
        all_ids = ids + ids2
        check(not bot_files(folder, all_ids), "no bot files after the server stopped")
        check(not usercache_bots(folder), "no bot names in usercache.json after the server stopped")
        summary["result"] = "passed"
        return summary
    finally:
        server.stop()
        with open(os.path.join(out, "console.log"), "w", encoding="utf-8") as fh:
            fh.write(scrub("\n".join(server.lines) + "\n", folder))


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    ap.add_argument("server_dir")
    ap.add_argument("out_dir")
    ap.add_argument("--expect-folia-refusal", action="store_true")
    ap.add_argument("--expect-spark", action="store_true")
    args = ap.parse_args(argv)
    summary = run(args.server_dir, args.out_dir, args.expect_folia_refusal, args.expect_spark)
    with open(os.path.join(args.out_dir, "summary.json"), "w", encoding="utf-8") as fh:
        json.dump(summary, fh, indent=2)
    print(json.dumps(summary, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main())
