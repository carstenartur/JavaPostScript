"""Smoke test for the compiled ES module. Arguments are module, trusted ICC and veraPDF."""
from pathlib import Path
from tempfile import TemporaryDirectory
import base64
import os
import subprocess
import sys
from playwright.sync_api import sync_playwright

module, profile, validator = sys.argv[1:]
with TemporaryDirectory() as tmp, sync_playwright() as pw:
    browser = pw.chromium.launch(executable_path=os.getenv("CHROME_BIN"))
    page = browser.new_page()
    page.route("https://test.invalid/", lambda r: r.fulfill(body="<html></html>", content_type="text/html"))
    page.route("https://test.invalid/ps.mjs", lambda r: r.fulfill(path=module, content_type="text/javascript"))
    if module.endswith(".wasm"):
        runtime = Path(module).with_name("classes.wasm-runtime.js")
        page.route("https://test.invalid/runtime.js", lambda r: r.fulfill(path=runtime, content_type="text/javascript"))
        page.route("https://test.invalid/ps.wasm", lambda r: r.fulfill(path=module, content_type="application/wasm"))
        page.route("https://test.invalid/ps.mjs", lambda r: r.fulfill(content_type="text/javascript", body="""
            import './runtime.js'
            const vm = await globalThis.TeaVM.wasmGC.load('https://test.invalid/ps.wasm')
            export const renderVectorPdf = vm.exports.renderVectorPdf
        """))
    page.goto("https://test.invalid/")
    encoded = page.evaluate("""async profile => {
        const {renderVectorPdf} = await import('/ps.mjs')
        const input = '1 0 0 setrgbcolor 12 20 85 60 rectfill showpage ' +
          '12 10 translate 1.5 0.8 scale 0 0 100 120 rectclip ' +
          '0 0 1 setrgbcolor [6 2] 1 setdash 3 setlinewidth ' +
          '0 5 moveto 60 120 90 40 130 60 curveto stroke showpage'
        const id = String.fromCharCode(...crypto.getRandomValues(new Uint8Array(16)))
        return btoa(renderVectorPdf(input,100000,180,120,atob(profile),id))
    }""", base64.b64encode(Path(profile).read_bytes()).decode())
    browser.close()
    pdf = Path(tmp) / 'browser.pdf'
    pdf.write_bytes(base64.b64decode(encoded))
    assert b'/Count 2 ' in pdf.read_bytes()
    report = subprocess.check_output([validator,'--format','text','-f','2b',str(pdf)],text=True)
    print(report)
    assert any(line.startswith('PASS ') and line.endswith(' 2b') for line in report.splitlines())
