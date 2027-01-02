#!/usr/bin/env python3
"""Waits for a SonarQube analysis to be processed, then writes its findings as summary.md, issues.csv and hotspots.csv.

The summary suggests a small batch of issues to fix, and with --previous says what changed since an earlier report.
"""
import argparse
import csv
import json
import os
import time
import urllib.parse
import urllib.request
from collections import Counter
from pathlib import Path

SEVERITIES = ["BLOCKER", "CRITICAL", "MAJOR", "MINOR", "INFO"]
TYPES = {"BUG": "Bug", "VULNERABILITY": "Vulnerability", "CODE_SMELL": "Code smell"}
METRICS = {"ncloc": "Lines of code", "sqale_index": "Estimated technical debt (hours)",
           "coverage": "Coverage (%)", "duplicated_lines_density": "Duplicated lines (%)"}
PAGE_SIZE = 500
SEARCH_LIMIT = 10_000  # SonarQube returns no result beyond this one for a single search.
SUGGESTED_ISSUES = 10
LISTED_RULES = 20


class Sonar:
    def __init__(self, url, token):
        self.url = url.rstrip("/")
        self.token = token

    def get(self, path, **parameters):
        request = urllib.request.Request(f"{self.url}/api/{path}?{urllib.parse.urlencode(parameters)}",
                                         headers={"Authorization": f"Bearer {self.token}"})
        with urllib.request.urlopen(request, timeout=60) as response:
            return json.load(response)

    def search(self, path, key, **parameters):
        """Every result of a paged search, and how many of them SonarQube could not return."""
        results, page = [], 1
        while True:
            answer = self.get(path, ps=PAGE_SIZE, p=page, **parameters)
            results += answer[key]
            total = answer["paging"]["total"]
            if not answer[key] or len(results) >= min(total, SEARCH_LIMIT):
                return results, total - len(results)
            page += 1


def wait_for_processing(sonar, task_file, timeout_seconds=900):
    """The upload returns before the server has processed it; until then a search misses the findings."""
    properties = dict(line.split("=", 1) for line in Path(task_file).read_text().splitlines() if "=" in line)
    deadline = time.monotonic() + timeout_seconds
    while time.monotonic() < deadline:
        task = sonar.get("ce/task", id=properties["ceTaskId"])["task"]
        if task["status"] == "SUCCESS":
            return
        if task["status"] in ("FAILED", "CANCELED"):
            raise SystemExit(f"SonarQube could not process the analysis: {task.get('errorMessage', task['status'])}")
        time.sleep(5)
    raise SystemExit(f"SonarQube did not process the analysis within {timeout_seconds} s")


def module_of(path, modules):
    return next((module for module in modules if path.startswith(module + "/")), "(root)")


def maven_modules():
    """The directories with a pom.xml, deepest first, so that a file belongs to its innermost module."""
    found = [pom.parent.as_posix() for pom in Path(".").rglob("pom.xml") if "target" not in pom.parts]
    return sorted((module for module in found if module != "."), key=len, reverse=True)


def table(header, rows):
    def line(cells):
        return "| " + " | ".join(str(cell).replace("|", "\\|").replace("\n", " ") for cell in cells) + " |"
    return "\n".join([line(header), "|" + "---|" * len(header)] + [line(row) for row in rows]) + "\n"


def write_csv(path, header, rows):
    with open(path, "w", newline="", encoding="utf-8") as file:
        writer = csv.writer(file)
        writer.writerow(header)
        writer.writerows(rows)


def priority(issue):
    """Bugs and vulnerabilities before code smells, then the most severe, then by rule so that a batch stays focused."""
    return issue[1] == TYPES["CODE_SMELL"], SEVERITIES.index(issue[0]), issue[2], issue[4], int(issue[5] or 0)


def identity(issue):
    """What stays the same when an edit elsewhere in the file moves the issue to another line."""
    return issue[2], issue[4], issue[6]


def trend(issues, previous):
    if not previous or not (Path(previous) / "issues.csv").is_file():
        return "There is no earlier report to compare with.\n"
    with open(Path(previous) / "issues.csv", newline="", encoding="utf-8") as file:
        before = Counter(identity(row) for row in list(csv.reader(file))[1:])
    now = Counter(identity(issue) for issue in issues)
    return table(["Open before", "Resolved", "New", "Open now"],
                 [(before.total(), (before - now).total(), (now - before).total(), now.total())])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for option in ("--url", "--project", "--task-file", "--output"):
        parser.add_argument(option, required=True)
    parser.add_argument("--previous", help="directory of an earlier report")
    options = parser.parse_args()
    sonar = Sonar(options.url, os.environ["SONAR_TOKEN"])
    wait_for_processing(sonar, options.task_file)

    modules = maven_modules()
    issues, missing = [], 0
    for severity in SEVERITIES:
        found, left_out = sonar.search("issues/search", "issues", components=options.project, resolved="false",
                                       severities=severity)
        missing += left_out
        for issue in found:
            path = issue["component"].split(":", 1)[-1]
            issues.append((severity, TYPES.get(issue["type"], issue["type"]), issue["rule"],
                           module_of(path, modules), path, issue.get("line", ""), issue["message"],
                           issue.get("effort", "")))
    issues.sort(key=priority)
    hotspots, hotspots_missing = sonar.search("hotspots/search", "hotspots", project=options.project,
                                              status="TO_REVIEW")
    hotspots = [(spot["vulnerabilityProbability"], spot["ruleKey"],
                 module_of(spot["component"].split(":", 1)[-1], modules), spot["component"].split(":", 1)[-1],
                 spot.get("line", ""), spot["message"]) for spot in hotspots]
    measures = sonar.get("measures/component", component=options.project, metricKeys=",".join(METRICS))
    values = {measure["metric"]: measure["value"] for measure in measures["component"]["measures"]}
    if "sqale_index" in values:
        values["sqale_index"] = round(int(values["sqale_index"]) / 60)
    if not values.get("ncloc"):
        raise SystemExit("SonarQube analyzed no code")

    output = Path(options.output)
    output.mkdir(parents=True, exist_ok=True)
    write_csv(output / "issues.csv", ["severity", "type", "rule", "module", "file", "line", "message", "effort"], issues)
    write_csv(output / "hotspots.csv", ["priority", "rule", "module", "file", "line", "message"], hotspots)

    by_type = Counter((issue[0], issue[1]) for issue in issues)
    by_module = Counter((issue[3], issue[0]) for issue in issues)
    spots_by_module = Counter(spot[2] for spot in hotspots)
    names = sorted({issue[3] for issue in issues} | set(spots_by_module))
    parts = ["# SonarQube review\n",
             table(["Measure", "Value"], [(label, values.get(metric, "not reported"))
                                          for metric, label in METRICS.items()]
                   + [("Open issues", len(issues) + missing),
                      ("Security hotspots to review", len(hotspots) + hotspots_missing)])]
    if missing or hotspots_missing:
        parts.append(f"> SonarQube could not return {missing} issues and {hotspots_missing} hotspots, so the tables "
                     "and files below leave them out.\n")
    parts += ["## Since the previous review\n", trend(issues, options.previous),
              "## Suggested for this week\n",
              "Bugs and vulnerabilities first, then the most severe code smells.\n",
              table(["Severity", "Type", "Rule", "Location", "Message", "Effort"],
                    [(issue[0].capitalize(), issue[1], issue[2], f"`{issue[4]}:{issue[5]}`", issue[6], issue[7])
                     for issue in issues[:SUGGESTED_ISSUES]]),
              "## Issues by severity\n",
              table(["Severity", *TYPES.values()],
                    [(severity.capitalize(), *(by_type[severity, kind] for kind in TYPES.values()))
                     for severity in SEVERITIES]),
              "## Findings by module\n",
              table(["Module", *(severity.capitalize() for severity in SEVERITIES), "Hotspots"],
                    [(name, *(by_module[name, severity] for severity in SEVERITIES), spots_by_module[name])
                     for name in names]),
              f"## Most frequent rules (up to {LISTED_RULES})\n",
              table(["Rule", "Issues"], Counter(issue[2] for issue in issues).most_common(LISTED_RULES)),
              "Every finding is in `issues.csv` and `hotspots.csv`, in this run's `sonarqube-report` artifact.\n"]
    (output / "summary.md").write_text("\n".join(parts), encoding="utf-8")
    print(f"{len(issues)} issues and {len(hotspots)} hotspots written to {output}")


if __name__ == "__main__":
    main()
