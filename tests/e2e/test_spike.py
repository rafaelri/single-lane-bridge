"""GO/NO-GO: javac + TeaVM run in a worker, and the generated program runs threads with wait/notify."""


def test_spike(context, page, site_url):
    sizes = []
    context.on("response", lambda r: sizes.append(int(r.headers.get("content-length", "0") or 0)))
    page.goto(site_url + "/spike.html")
    page.wait_for_function("window.SPIKE", timeout=180_000)
    s = page.evaluate("window.SPIKE")
    print("\nSPIKE timings: load %sms, first compile %sms + generate %sms, second build %sms, downloaded %.1f MB"
          % (s.get("loadMs"), s.get("compileMs"), s.get("generateMs"), s.get("secondBuildMs"), sum(sizes) / 1e6))
    print("SPIKE details:", {k: v for k, v in s.items() if k not in ("rawCodes",)})
    print("raw output codes:", s.get("rawCodes"))
    assert s["firstOk"], s.get("diagnostics")
    assert s["outputFiles"] == ["bridge/DefaultTrafficController.class"]
    assert s["frames"] >= 10
    assert s["bothDirections"]
    assert not s["crashSeen"]
    assert "ação 1" in s["stdout"]
    assert s["secondBuildMs"] < 10_000
    assert sum(sizes) < 30_000_000
