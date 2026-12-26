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
            export const renderRgba = vm.exports.renderRgba
        """))
    page.goto("https://test.invalid/")
    encoded = page.evaluate("""async profile => {
        const {renderVectorPdf,renderRgba} = await import('/ps.mjs')
        const raw=renderRgba('1 0 0 setrgbcolor 2 3 6 5 rectfill showpage',100000,16,12,32,24)
        if(raw.length!==32*24*4) throw Error('RGBA length')
        for(let y=0;y<24;y++)for(let x=0;x<32;x++){
            const start=(y*32+x)*4
            const red=x>=4 && x<16 && y>=8 && y<18
            for(let c=0;c<4;c++)
                if(raw.charCodeAt(start+c)!==(red&&(c===1||c===2)?0:255))throw Error('RGBA mismatch')
        }
        const input = '1 0 0 setrgbcolor 12 20 85 60 rectfill showpage ' +
          '12 10 translate 1.5 0.8 scale 0 0 100 120 rectclip ' +
          '0 0 1 setrgbcolor [6 2] 1 setdash 3 setlinewidth ' +
          '0 5 moveto 60 120 90 40 130 60 curveto stroke showpage ' +
          '<< /ShadingType 2 /ColorSpace /DeviceRGB /Coords [0 0 180 0] ' +
          '/Extend [true true] /Function << /FunctionType 2 /Domain [0 1] ' +
          '/C0 [1 0 0] /C1 [0 0 1] /N 1 >> >> shfill showpage ' +
          '180 120 scale 2 1 8 [2 0 0 -1 0 1] {<ff00000000ff>} false 3 colorimage showpage'
        const pages=input.split('showpage')
        for (const i of [2,3]) {
            const rgba=renderRgba(pages[i]+'showpage',100000,180,120,180,120)
            if(rgba.charCodeAt(4*(60*180+10))<220 ||
               rgba.charCodeAt(4*(60*180+169)+2)<220 ||
               rgba.charCodeAt(4*(60*180+10)+1)!==0) throw Error('Bad raster or gradient')
        }
        const id = String.fromCharCode(...crypto.getRandomValues(new Uint8Array(16)))
        return btoa(renderVectorPdf(input,100000,180,120,atob(profile),id))
    }""", base64.b64encode(Path(profile).read_bytes()).decode())
    browser.close()
    pdf = Path(tmp) / 'browser.pdf'
    pdf.write_bytes(base64.b64decode(encoded))
    assert b'/Count 4 ' in pdf.read_bytes()
    assert b'/ShadingType 2' in pdf.read_bytes()
    assert b'/Subtype /Image' in pdf.read_bytes()
    import fitz
    with fitz.open(pdf) as doc:
        for i in [2,3]:
            bitmap=doc[i].get_pixmap()
            assert bitmap.pixel(10,60)[0]>220 and bitmap.pixel(169,60)[2]>220
        assert 90<doc[2].get_pixmap().pixel(90,60)[0]<160
    report = subprocess.check_output([validator,'--format','text','-f','2b',str(pdf)],text=True)
    print(report)
    assert any(line.startswith('PASS ') and line.endswith(' 2b') for line in report.splitlines())
