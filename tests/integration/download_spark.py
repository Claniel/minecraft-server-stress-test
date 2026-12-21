#!/usr/bin/env python3
"""Download the newest spark release for Paper from Modrinth and check its SHA-512.

  python3 download_spark.py DEST_FOLDER
"""
import hashlib
import json
import os
import sys
import urllib.parse
import urllib.request

API = "https://api.modrinth.com/v2/project/spark/version"
USER_AGENT = "minecraft-server-stress-test-ci/1.0 (+https://github.com/Claniel/minecraft-server-stress-test)"


def get(url):
    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(req, timeout=120) as resp:
        return resp.read()


def main(argv):
    dest = argv[1]
    query = urllib.parse.urlencode({"loaders": json.dumps(["paper", "bukkit"])})
    versions = json.loads(get(f"{API}?{query}"))
    release = next(v for v in versions if v.get("version_type") == "release")
    file = next((f for f in release["files"] if f.get("primary")), release["files"][0])
    data = get(file["url"])
    if hashlib.sha512(data).hexdigest() != file["hashes"]["sha512"]:
        raise SystemExit("sha512 mismatch")
    os.makedirs(dest, exist_ok=True)
    with open(os.path.join(dest, file["filename"]), "wb") as fh:
        fh.write(data)
    print(f"spark {release['version_number']}: {file['filename']}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
