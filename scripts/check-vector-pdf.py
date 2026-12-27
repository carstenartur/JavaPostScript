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
            export const exportRaster = vm.exports.exportRaster
            export const openFirstRaster = vm.exports.openFirstRaster
            export const pinRasterPage = vm.exports.pinRasterPage
            export const dropRasterCheckpoint = vm.exports.dropRasterCheckpoint
            export const openTrustedRasterJob = vm.exports.openTrustedRasterJob
            export const openRasterJob = vm.exports.openRasterJob
            export const selectRasterPage = vm.exports.selectRasterPage
            export const finishRasterJob = vm.exports.finishRasterJob
            export const openRasterPage = vm.exports.openRasterPage
            export const copyRasterBand = vm.exports.copyRasterBand
            export const readRasterBand = vm.exports.readRasterBand
            export const streamRasterBand = vm.exports.streamRasterBand
            export const clearRasterPage = vm.exports.clearRasterPage
            export const renderVectorPdf = vm.exports.renderVectorPdf
            export const renderRgbaBand = vm.exports.renderRgbaBand
            export const renderRgba = vm.exports.renderRgba
        """))
    page.goto("https://test.invalid/")
    page.evaluate("""async ()=>{
        const {openFirstRaster, openRasterPage, openTrustedRasterJob, dropRasterCheckpoint, pinRasterPage, finishRasterJob, selectRasterPage, openRasterJob, copyRasterBand, readRasterBand, streamRasterBand, clearRasterPage}=await import('/ps.mjs')
        openFirstRaster("1 0 0 setrgbcolor 0 0 12 12 rectfill showpage 0 0 12 12 rectfill showpage",
            1000000,100,100,600)
        const band=readRasterBand(100,100,64,36)
        if(band.length!==14400 || band.charCodeAt(0)!==255 || band.charCodeAt(1)!==0)
            throw Error('Wrong device or page')
        const chunks=[]
        streamRasterBand(100,100,64,36,s=>chunks.push(s))
        if(chunks.join('')!==band)throw Error('Incorrect pixel transfer')
        const job='/box {0 0 20 20 rectfill} def 1 0 0 setrgbcolor box showpage '+
                  '0 0 1 setrgbcolor box showpage 0 1 0 setrgbcolor box showpage'
        for(const number of [1,3,2,1]){
            openRasterPage(job,1000000,101,101,600,number)
            const expected=readRasterBand(101,101,98,3)
            const bytes=new Uint8Array(4*101*3)
            const view=new DataView(bytes.buffer)
            let written=0
            copyRasterBand(101,101,98,3,(offset,n,...words)=>{
                if(offset!==written || n!==Math.min(8,303-offset))throw Error('Incorrect block')
                for(let j=0;j<n;j++)view.setUint32(4*written++,words[j],true)
            })
            if(written!==303 || bytes.some((v,i)=>v!==expected.charCodeAt(i)) ||
               bytes[[0,0,2,1][number]]!==255 || bytes[3]!==255)
                throw Error('Wrong page or packed pixel')
        }
        openRasterJob(job,1000000,101,101,600)
        for(const [number,status] of [[1,0],[2,1],[2,2],[3,1],[1,0]]){
            if(selectRasterPage(number)!==status)throw Error('Incorrect continuation')
            const pixel=readRasterBand(101,101,98,3)
            if(pixel.charCodeAt([0,0,2,1][number])!==255)throw Error('Wrong job page')
        }
        if(finishRasterJob())throw Error('Missed extra output')
        const mutable='/a [4] def a 0 get 0 10 10 rectfill showpage '+
            'a 0 8 put 0 0 1 setrgbcolor box showpage a 0 get 8 ne {unexpected} if box showpage'
        const source='/box {0 0 20 20 rectfill} def '+mutable
        openRasterJob(source,1000000,101,101,600)
        selectRasterPage(2)
        const pinned=readRasterBand(101,101,98,3)
        if(!pinRasterPage(4000000) || selectRasterPage(3)!==0 || selectRasterPage(2)!==3 ||
           readRasterBand(101,101,98,3)!==pinned || selectRasterPage(3)!==1 || !finishRasterJob())
            throw Error('Checkpoint restore or resume')
        openRasterJob(source,1000000,101,101,600)
        selectRasterPage(1)
        if(pinRasterPage(1) || !pinRasterPage(4000000))throw Error('Checkpoint budget')
        selectRasterPage(3)
        if(selectRasterPage(2)!==3)throw Error('Restore then advance')
        if(!pinRasterPage(4000000))throw Error('Repin')
        dropRasterCheckpoint()
        if(selectRasterPage(3)!==0 || selectRasterPage(2)!==0)throw Error('Stale checkpoint')
        let denied=false
        try {openRasterJob(source,120000001,101,101,600)}catch(e){denied=true}
        if(!denied)throw Error('Default budget changed')
        openTrustedRasterJob(source,600000000,101,101,600)
        if(selectRasterPage(3)!==0 || !finishRasterJob())throw Error('Trusted job')
        openRasterJob('2 {0 0 10 10 rectfill showpage} repeat',1000000,101,101,600)
        if(selectRasterPage(1)!==0 || pinRasterPage(4000000) || selectRasterPage(2)!==0 || !finishRasterJob())
            throw Error('Nested fallback')
        let closed=false
        try {selectRasterPage(1)}catch(e){closed=true}
        if(!closed)throw Error('Job still open')
        clearRasterPage()
        let invalid=false
        try {readRasterBand(100,100,0,1)}catch(e){invalid=true}
        if(!invalid)throw Error('Stale page')
    }""")
    if os.getenv("RASTER_GS"):
        errors=[]
        for cap in range(3):
            for join in range(3):
                source=(f"{cap} setlinecap {join} setlinejoin 4 setlinewidth 3 setmiterlimit "
                        "8 15 moveto 25 65 lineto 48 32 lineto 100 52 lineto stroke "
                        "[14 5 3] 2 setdash 8 7 moveto 22 44 72 2 110 26 curveto stroke showpage")
                pixels=base64.b64decode(page.evaluate("""async source=>{
                    const {renderRgba}=await import('/ps.mjs')
                    return btoa(renderRgba(source,100000,120,72,1000,600))
                }""",source))
                ref=subprocess.run(["gs","-q","-dSAFER","-dNOPAUSE","-dBATCH","-sDEVICE=pgmraw",
                                    "-dGraphicsAlphaBits=4","-r600","-g1000x600","-sOutputFile=-","-"],
                                    input=source.encode(),capture_output=True,check=True).stdout
                assert ref.startswith(b'P5') and len(pixels)==2400000
                expected=ref.split(b'\n255\n',1)[1]
                assert len(expected)==600000
                errors.append(sum(abs(a-b) for a,b in zip(pixels[::4],expected))/len(expected))
        print(module,"600 dpi Ghostscript MAE mean/max",sum(errors)/len(errors),max(errors))
        assert max(errors)<2
    if os.getenv("RASTER_600"):
        print(module,"4960x7016 ms",page.evaluate("""async ()=>{
            const {renderRgbaBand}=await import('/ps.mjs')
            const start=performance.now()
            for(let top=0;top<7016;top+=128){
                const n=Math.min(128,7016-top)
                const raw=renderRgbaBand('2.4 834.72 24 2.4 rectfill showpage',100000,
                    595.2,841.92,4960,7016,top,n)
                if(raw.length!==4*n*4960 || raw.charCodeAt(4*4960*45+100)!==(top===0?0:255))
                    throw Error('Bad output strip '+top)
            }
            return performance.now()-start
        }"""))
    encoded = page.evaluate("""async profile => {
        const {renderVectorPdf,renderRgba,renderRgbaBand} = await import('/ps.mjs')
        const path='2 setlinewidth 1 setlinecap [3 2 1] 1 setdash 1 1 moveto 3 12 9 2 15 11 curveto stroke showpage'
        const args=[path,100000,16,12,160,120]
        const whole=renderRgba(...args)
        const {exportRaster,clearRasterPage}=await import('/ps.mjs')
        const encode=pdf=>{
            const parts=[]
            exportRaster(...args,17,pdf,bytes=>parts.push(Uint8Array.from(bytes,c=>c.charCodeAt(0))))
            return new Blob(parts)
        }
        const decoded=await createImageBitmap(encode(false))
        const ctx=new OffscreenCanvas(160,120).getContext('2d')
        ctx.drawImage(decoded,0,0)
        decoded.close()
        if(ctx.getImageData(0,0,160,120).data.some((v,i)=>whole.charCodeAt(i)!==v))
            throw Error('Bad PNG rows')
        if(!(await encode(true).text()).includes('/Subtype /Image'))throw Error('Missing PDF image')
        clearRasterPage()
        let concat=''
        for(let top=0;top<120;top+=17)concat+=renderRgbaBand(...args,top,Math.min(17,120-top))
        if(whole!==concat || !whole.includes(String.fromCharCode(0)))throw Error('Stroke band mismatch')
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
