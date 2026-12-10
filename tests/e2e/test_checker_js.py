"""checker.js (TeaVM-built) gives the same verdicts in the browser as the JVM tests."""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


def _check_in_browser(page, site_url, name, path):
    page.goto(site_url + "/spike.html")  # any same-origin page
    data = list(path.read_bytes())
    return page.evaluate("""async ([name, data]) => {
        const { check } = await import('/checker.js');
        return check(name, new Int8Array(data));
    }""", [name, data])


def test_allows_student_class(page, site_url, site_dir):
    stub = ROOT / "sim/target/classes/bridge/DefaultTrafficController.class"
    assert _check_in_browser(page, site_url, "bridge/DefaultTrafficController.class", stub) == ""


def test_rejects_other_top_level_class(page, site_url, site_dir):
    other = ROOT / "sim/target/classes/bridge/TrafficController.class"
    assert _check_in_browser(page, site_url, "bridge/TrafficController.class", other) == \
        "Only nested classes are allowed: bridge.TrafficController"
