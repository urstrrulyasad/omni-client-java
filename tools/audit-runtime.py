#!/usr/bin/env python3
"""Check resolved Maven compile/runtime Maven coordinates against the public OSV API."""
import json
import re
import sys
import urllib.request

if len(sys.argv) != 2:
    sys.exit("Usage: python3 tools/audit-runtime.py runtime-deps.txt")
coords = set()
with open(sys.argv[1], encoding="utf-8") as source:
    for line in source:
        if "(optional)" in line:
            continue
        match = re.match(r"\s+([^ :]+):([^ :]+):jar:(?:[^ :]+:)?([^ :]+):(compile|runtime)\b", line)
        if match and match.group(1) != "io.github.urstrrulyasad":
            coords.add((match.group(1) + ":" + match.group(2), match.group(3)))
if not coords:
    sys.exit("No resolved dependencies found; not a successful scan")
coords = sorted(coords)
queries = [{"package": {"ecosystem": "Maven", "name": n}, "version": v} for n, v in coords]
request = urllib.request.Request("https://api.osv.dev/v1/querybatch",
                                 data=json.dumps({"queries": queries}).encode(),
                                 headers={"Content-Type": "application/json"})
with urllib.request.urlopen(request, timeout=60) as response:
    results = json.load(response)["results"]
if len(results) != len(coords):
    sys.exit("Incomplete OSV response")
flagged = 0
for (name, version), result in zip(coords, results):
    if result.get("vulns"):
        flagged += 1
        print(name, version, ", ".join(v["id"] for v in result["vulns"]))
print(f"Scanned {len(coords)} coordinates; {flagged} matched advisories.")
sys.exit(1 if flagged else 0)
