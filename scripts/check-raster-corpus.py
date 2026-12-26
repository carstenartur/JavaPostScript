"""Compare a trusted local EPS corpus with RGB24 Ghostscript references at 600 dpi.

Run from the corpus directory with the path to target/browser as argument.
72.tsv lists relative source paths and x, y, width, height in points. Reference
files are gs98/600-<source basename>.zst. Optionally supply packed host fonts.
Requires Python zstandard and Playwright with Chromium. Reference rows are streamed.
Use separate export processes for measurements without the comparison harness.
"""
import argparse
import json
import os
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from threading import Thread

import zstandard
from playwright.sync_api import sync_playwright


parser = argparse.ArgumentParser()
parser.add_argument('modules', type=Path)
faces = parser.add_mutually_exclusive_group()
faces.add_argument('--fonts', type=Path)
faces.add_argument('--base35', type=Path, help='local URW Base35 OTF directory')
parser.add_argument('--cmyk', type=Path, help='optional 21^4 sampled CMYK table')
parser.add_argument('--budget', type=int, default=120_000_000)
parser.add_argument('--rows', type=int, default=192)
parser.add_argument('--runtime', choices=['js','wasm'], default='wasm')
parser.add_argument('--measure', action='store_true', help='use AFP tools/measure_process.py on PYTHONPATH')
selection = parser.add_mutually_exclusive_group()
selection.add_argument('--indices', type=int, nargs='+')
selection.add_argument('--cases', type=Path, help='two columns: zero-based document index and one-based page')
parser.add_argument('--start', type=int, default=0)
parser.add_argument('--step', type=int, default=1)
args = parser.parse_args()
rows = [line.split() for line in Path('72.tsv').read_text().splitlines()]


if args.cases:
    jobs = [tuple(map(int, line.split())) for line in args.cases.read_text().splitlines() if line.strip()]
    if not jobs or any(len(job)!=2 or not 0<=job[0]<len(rows) or job[1]<1 for job in jobs):
        parser.error('Invalid document or page')
else:
    jobs = [(i,1) for i in args.indices or range(args.start,len(rows),args.step)]


def extent(points):
    return (int(points)*25+2)//3


def base_fonts(directory):
    aliases = {'NimbusSansNarrow': 'Helvetica-Narrow', 'NimbusSans': 'Helvetica',
               'NimbusRoman': 'Times', 'NimbusMonoPS': 'Courier', 'C059': 'NewCenturySchlbk',
               'URWBookman': 'Bookman', 'StandardSymbolsPS': 'Symbol', 'D050000L': 'ZapfDingbats',
               'Z003': 'ZapfChancery', 'P052': 'Palatino', 'URWGothic': 'AvantGarde'}
    data = bytearray()
    for path in sorted(directory.glob('*.otf')):
        family, _, style = path.stem.partition('-')
        if family not in aliases:
            continue
        name = aliases[family]
        if name.startswith(('Courier', 'Helvetica')):
            style = '' if style == 'Regular' else style.replace('Italic', 'Oblique')
        elif name == 'Times' and style == 'Regular':
            style = 'Roman'
        if style:
            name += '-' + style.replace('BdIta', 'BoldItalic')
        font = path.read_bytes()
        data.extend(f'{name}:{len(font)}:'.encode('ascii'))
        data.extend(font)
    return bytes(data)


if args.rows < 1 or args.step < 1 or args.start < 0:
    parser.error('Invalid row count, start or step')
if args.indices and (len(set(args.indices))!=len(args.indices) or any(i<0 or i>=len(rows) for i in args.indices)):
    parser.error('Expected distinct zero-based manifest indices')
fonts = base_fonts(args.base35) if args.base35 else args.fonts.read_bytes() if args.fonts else b''


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def do_GET(self):
        mime = 'application/octet-stream'
        if self.path == '/':
            data, mime = b'<html></html>', 'text/html'
        elif self.path == '/fonts':
            data = fonts
        elif self.path == '/colors':
            data = args.cmyk.read_bytes() if args.cmyk else b''
        elif self.path in ('/postscript.js', '/postscript.wasm', '/classes.wasm-runtime.js'):
            data = (args.modules / self.path[1:]).read_bytes()
            mime = 'application/wasm' if self.path.endswith('.wasm') else 'text/javascript'
        elif self.path[:2] in ('/s', '/r') and self.path[2:].isdigit() and int(self.path[2:]) < len(jobs):
            index, number = jobs[int(self.path[2:])]
            filename, _, _, width, height = rows[index]
            source = Path(filename)
            if self.path[1] == 's':
                data = source.read_bytes()
            else:
                size = 3*extent(width)*extent(height)
                suffix = '' if number==1 else f'-p{number}'
                reference = Path('gs98', '600-'+source.name+suffix+'.zst')
                if not reference.is_file():
                    self.send_error(404)
                    return
                with reference.open('rb') as raw:
                    with zstandard.ZstdDecompressor().stream_reader(raw) as stream:
                        self.send_response(200)
                        self.send_header('Content-Length', str(size))
                        self.end_headers()
                        try:
                            while chunk := stream.read(262144):
                                self.wfile.write(chunk)
                        except (BrokenPipeError, ConnectionResetError):
                            pass
                        return
        else:
            self.send_error(404)
            return
        self.send_response(200)
        self.send_header('Content-Type', mime)
        self.send_header('Content-Length', str(len(data)))
        self.end_headers()
        self.wfile.write(data)


with ThreadingHTTPServer(('127.0.0.1', 0), Handler) as server, sync_playwright() as pw:
    Thread(target=server.serve_forever, daemon=True).start()
    browser = pw.chromium.launch(executable_path=os.getenv('CHROME_BIN'))
    if args.measure:
        import psutil
        from measure_process import ProcessPeaks
        pid = next(p.pid for p in psutil.Process().children(recursive=True)
                   if '--remote-debugging-pipe' in p.cmdline())
        peaks = ProcessPeaks(pid)
        peaks.__enter__()

    def fresh_page():
        page = browser.new_page()
        page.goto('http://127.0.0.1:%d/' % server.server_port)
        page.evaluate("""async runtime => {
            if(runtime==='js') window.mod=await import('/postscript.js')
            else {
                await import('/classes.wasm-runtime.js')
                window.mod=(await TeaVM.wasmGC.load('/postscript.wasm')).exports
            }
            window.binary=async path=>{
                const response=await fetch(path)
                if(!response.ok) throw Error(path)
                const a=new Uint8Array(await response.arrayBuffer())
                let s=''
                for(let i=0;i<a.length;i+=8192)s+=String.fromCharCode(...a.subarray(i,i+8192))
                return s
            }
            mod.setRasterFonts(await binary('/fonts'))
            const colors=await binary('/colors')
            if(colors)mod.setRasterCmyk(21,colors)
        }""", args.runtime)
        return page

    page = None
    for ordinal, (n, number) in enumerate(jobs):
        if page is None or ordinal % 30 == 0:
            if page:
                page.close()
            page = fresh_page()
        filename, x, y, width, height = rows[n]
        try:
            result = page.evaluate(r"""async ([n,x,y,w,h,budget,rows,number])=>{
                const source=((x||y)?(-x)+' '+(-y)+' translate\n':'')+await binary('/s'+n)
                const start=performance.now()
                if(number===1)mod.openFirstRaster(source,budget,w,h,600)
                else mod.openRasterPage(source,budget,w,h,600,number)
                let ms=performance.now()-start,error=0,ink=0,mass=0,reader,chunk,offset=0
                const openMs=ms
                const band=Math.min(rows,Math.floor(4000000/w))
                const buffer=new Uint8Array(4*w*Math.min(h,band))
                for(let top=0;top<h;top+=band){
                    const count=Math.min(band,h-top),before=performance.now()
                    let written=0
                    const add=s=>{
                        for(let i=0;i<s.length;i++)buffer[written++]=s.charCodeAt(i)
                    }
                    if(mod.copyRasterBand && new Uint8Array(new Uint32Array([1]).buffer)[0]===1){
                        const words=new Uint32Array(buffer.buffer,0,w*count)
                        mod.copyRasterBand(w,h,top,count,(i,len,a,b,c,d,e,f,g,h)=>{
                            words[i]=a;words[i+1]=b;words[i+2]=c;words[i+3]=d
                            words[i+4]=e;words[i+5]=f;words[i+6]=g;words[i+7]=h
                            written+=4*len
                        })
                    }else if(mod.streamRasterBand)mod.streamRasterBand(w,h,top,count,add)
                    else add(mod.readRasterBand(w,h,top,count))
                    if(written!==4*w*count)throw Error('Incorrect transfer size')
                    const raw=buffer.subarray(0,written)
                    ms+=performance.now()-before
                    if(raw.length!==4*w*count)throw Error('Incorrect image size')
                    if(!reader){
                        const ref=await fetch('/r'+n)
                        if(!ref.ok)throw Error('Missing reference')
                        reader=ref.body.getReader()
                    }
                    let j=0
                    while(j<raw.length){
                        if(!chunk || offset===chunk.length){
                            chunk=(await reader.read()).value
                            if(!chunk)throw Error('Truncated reference')
                            offset=0
                        }
                        // A network chunk can end between any two channels.
                        const end=Math.min(chunk.length,offset+3*w*count-j+Math.floor(j/4))
                        while(offset<end){
                            const a=raw[j++],b=chunk[offset++]
                            error+=Math.abs(a-b)
                            mass+=255-a
                            ink+=255-b
                            if((j&3)===3)j++
                        }
                    }
                }
                if(offset!==chunk.length || !(await reader.read()).done)throw Error('Extra reference data')
                mod.clearRasterPage()
                const mae=error/(w*h*3*255)
                // Relative error is undefined on blank references. Keep the nonblank gate.
                if(ink===0)return {ms,openMs,bandMs:ms-openMs,mae,inkError:null,mass,blankReference:true,pass:false}
                return {ms,openMs,bandMs:ms-openMs,mae,inkError:error/ink,mass,pass:mae<=.02 && error<=ink*.2 && mass>0}
            }""", [ordinal, int(x), int(y), extent(width), extent(height), args.budget, args.rows, number])
        except Exception as exc:
            result = {'pass': False, 'error': str(exc).splitlines()[0][:160]}
            if page.is_closed() or 'crashed' in str(exc):
                page = None
        print(json.dumps({'index': n, 'file': filename, 'page': number, **result}), flush=True)
    if args.measure:
        peaks.__exit__()
    browser.close()
    server.shutdown()
