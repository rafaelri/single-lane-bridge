"""GitHub Pages serves the site under /<repo>/: everything must use relative URLs."""
import shutil

from conftest import _serve


def test_works_under_a_subfolder(page, site_dir, tmp_path):
    shutil.copytree(site_dir, tmp_path / "single-lane-bridge")
    server = _serve(tmp_path)
    try:
        page.goto(f"http://127.0.0.1:{server.server_address[1]}/single-lane-bridge/")
        page.wait_for_function("(window.__results || 0) > 0", timeout=60_000)
        assert page.inner_text("#status").startswith("✔ Built")
        page.click("#add-left")
        page.wait_for_function("(window.__lastFrame || '').includes(',R,')", timeout=5_000)
        assert page.errors == []
    finally:
        server.shutdown()
