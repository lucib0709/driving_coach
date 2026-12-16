"""Require executed, passing instrumentation tests. An empty device list is not a pass."""

from pathlib import Path
import sys
import xml.etree.ElementTree as ET

if __name__ == "__main__":
    cases = [case for root in sys.argv[1:] for f in Path(root).rglob("TEST-*.xml")
             for case in ET.parse(f).iter("testcase")]
    if not cases or any(any(c.tag in {"failure", "error", "skipped"} for c in case) for case in cases):
        sys.exit("Missing, skipped, or failing test results")
    print(f"{len(cases)} passing cases")
