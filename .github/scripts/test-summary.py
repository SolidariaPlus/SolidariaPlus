#!/usr/bin/env python3
"""Markdown table of the JUnit XML reports of each service, for the job summary of GitHub.

Usage: test-summary.py <title> <glob> [<glob> ...]
"""

import glob
import sys
import xml.etree.ElementTree as ET

COUNTERS = ("tests", "failures", "errors", "skipped")


def main():
    title, patterns = sys.argv[1], sys.argv[2:]
    totals = {}
    for pattern in patterns:
        for path in glob.glob(pattern, recursive=True):
            parts = path.replace("\\", "/").split("/")
            # services/<domain>/<service>/... ; reports outside services keep their folder.
            name = parts[2] if parts[0] == "services" and len(parts) > 2 else parts[0]
            row = totals.setdefault(name, dict.fromkeys(COUNTERS, 0))
            root = ET.parse(path).getroot()
            for suite in root.iter("testsuite"):
                for counter in COUNTERS:
                    row[counter] += int(suite.get(counter) or 0)

    print(f"### {title}\n")
    if not totals:
        print("No test report was produced.")
        return
    print("| Service | Tests | Failed | Skipped |")
    print("| --- | ---: | ---: | ---: |")
    for name, row in sorted(totals.items()):
        print(f"| {name} | {row['tests']} | {row['failures'] + row['errors']} | {row['skipped']} |")


if __name__ == "__main__":
    main()
