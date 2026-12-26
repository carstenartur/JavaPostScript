"""Compare a trusted local EPS corpus with RGB24 Ghostscript references at 600 dpi.

Run from the corpus directory with the path to target/browser as argument.
72.tsv lists relative source paths and x, y, width, height in points. Reference
files are gs98/600-<source basename>.zst. Optionally supply packed host fonts.
Requires Python zstandard and Playwright with Chromium. Comparison keeps the
reference bytes in Chromium, so measure renderer memory separately.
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
parser.add_argument('--fonts', type=Path)
parser.add_argument('--start', type=int, default=0)
parser.add_argument('--step', type=int, default=1)
args = parser.parse_args()
rows = [line.split() for line in Path('72.tsv').read_text().splitlines()]


def extent(points):
    return (int(points)*25+2)//3


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def do_GET(self):
        mime = 'application/octet-stream'
        if self.path == '/':
            data, mime = b'<html></html>', 'text/html'
        elif self.path == '/fonts':
            data = args.fonts.read_bytes() if args.fonts else b''
        elif self.path in ('/postscript.wasm', '/classes.wasm-runtime.js'):
            data = (args.modules / self.path[1:]).read_bytes()
            mime = 'application/wasm' if self.path.endswith('.wasm') else 'text/javascript'
        elif self.path[:2] in ('/s', '/r') and self.path[2:].isdigit() and int(self.path[2:]) < len(rows):
            filename, _, _, width, height = rows[int(self.path[2:])]
            source = Path(filename)
            if self.path[1] == 's':
                data = source.read_bytes()
            else:
                size = 3*extent(width)*extent(height)
                with open('gs98/600-'+source.name+'.zst', 'rb') as raw:
                    with zstandard.ZstdDecompressor().stream_reader(raw) as stream:
                        data = stream.read(size+1)
                if len(data) != size:
                    self.send_error(422)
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
    page = browser.new_page()
    page.goto('http://127.0.0.1:%d/' % server.server_port)
    page.evaluate("""async () => {
        await import('/classes.wasm-runtime.js')
        window.mod=(await TeaVM.wasmGC.load('/postscript.wasm')).exports
        window.binary=async path=>{
            const response=await fetch(path)
            if(!response.ok) throw Error(path)
            const a=new Uint8Array(await response.arrayBuffer())
            let s=''
            for(let i=0;i<a.length;i+=8192)s+=String.fromCharCode(...a.subarray(i,i+8192))
            return s
        }
        mod.setRasterFonts(await binary('/fonts'))
    }""")
    for n in range(args.start, len(rows), args.step):
        key, x, y, width, height = rows[n]
        try:
            result = page.evaluate(r"""async ([n,x,y,w,h])=>{
                const source=((x||y)?(-x)+' '+(-y)+' translate\n':'')+await binary('/s'+n)
                let ms=0,error=0,ink=0,mass=0,ref
                for(let top=0;top<h;top+=256){
                    const count=Math.min(256,h-top),start=performance.now()
                    const raw=mod.renderRgbaBand(source,1000000,w*.12,h*.12,w,h,top,count)
                    ms+=performance.now()-start
                    if(!ref)ref=new Uint8Array(await (await fetch('/r'+n)).arrayBuffer())
                    if(raw.length!==4*w*count || ref.length!==3*w*h)throw Error('Incorrect image size')
                    for(let j=0,k=3*w*top;j<raw.length;j+=4){
                        for(let c=0;c<3;c++){
                            const a=raw.charCodeAt(j+c),b=ref[k++]
                            error+=Math.abs(a-b)
                            mass+=255-a
                            ink+=255-b
                        }
                    }
                }
                const mae=error/(w*h*3*255)
                return {ms,mae,inkError:error/ink,pass:mae<=.02 && error<=ink*.2 && mass>0}
            }""", [n, int(x), int(y), extent(width), extent(height)])
        except Exception as exc:
            result = {'pass': False, 'error': str(exc).splitlines()[0][:160]}
        print(json.dumps({'index': n, 'file': key, **result}), flush=True)
    browser.close()
    server.shutdown()
