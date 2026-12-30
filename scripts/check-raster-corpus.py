"""Compare a trusted local EPS corpus with RGB24 Ghostscript references at 600 dpi.

Run from the corpus directory with the path to target/browser as argument.
72.tsv lists relative source paths and x, y, width, height in points. Reference
files are gs98/600-<source basename>.zst. Optionally supply packed host fonts.
Requires Python zstandard and Playwright with Chromium. Reference rows are streamed.
Use separate export processes for measurements without the comparison harness.

For exact pixel comparison add --pixel-hashes on both runs, using identical
inputs, fonts, resolution and --rows. The sha field hashes the concatenated
binary SHA-256 digests of the RGBA strips in display order. Hashing is outside
the render timer. Compare the JSONL files with compare-raster-runs.py.
"""
import argparse
import json
import os
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from threading import Lock, Thread

import zstandard
from playwright.sync_api import sync_playwright


parser = argparse.ArgumentParser()
parser.add_argument('modules', type=Path)
faces = parser.add_mutually_exclusive_group()
faces.add_argument('--fonts', type=Path)
faces.add_argument('--base35', type=Path, help='local URW Base35 OTF directory')
parser.add_argument('--cmyk', type=Path, help='optional 21^4 sampled CMYK table')
parser.add_argument('--ppm-stdin', action='store_true', help='stream complete P6 references from Ghostscript on stdin')
parser.add_argument('--resume-at', type=int,
                    help='explicitly render a suffix of a single complete job after replaying earlier pages')
parser.add_argument('--history-units', type=int,
                    help='use the browser navigator with this backward checkpoint allowance')
parser.add_argument('--gc-snapshots', action='store_true',
                    help='record Chromium heap after explicit collection outside each page timing')
parser.add_argument('--pin-after', type=int, help='pin once after this one-based navigation request')
parser.add_argument('--trusted-job', action='store_true', help='allow up to 600M operations for trusted navigation jobs')
parser.add_argument('--budget', type=int, default=120_000_000)
parser.add_argument('--rows', type=int, default=192)
parser.add_argument('--pixel-hashes', action='store_true',
                    help='record one SHA-256 fingerprint per page for compare-raster-runs.py')
parser.add_argument('--runtime', choices=['js','wasm'], default='wasm')
mode = parser.add_mutually_exclusive_group()
mode.add_argument('--replay', action='store_true', help='restart on each request in the same document tab')
mode.add_argument('--navigate', action='store_true',
                    help='reuse the interpreter for contiguous requests to the same input')
mode.add_argument('--complete', action='store_true', help='navigate consecutive pages and verify EOF')
parser.add_argument('--old-space-mib', type=int, help='Chromium V8 old-space cap in MiB')
parser.add_argument('--compact-v8', action='store_true',
                    help='reduce V8 nursery size for memory-constrained diagnostic runs')
parser.add_argument('--trace-memory', action='store_true',
                    help='sample Chromium PSS and performance.memory at each completed page')
parser.add_argument('--measure', action='store_true', help='use AFP tools/measure_process.py on PYTHONPATH')
selection = parser.add_mutually_exclusive_group()
selection.add_argument('--indices', type=int, nargs='+')
selection.add_argument('--cases', type=Path, help='two columns: zero-based document index and one-based page')
parser.add_argument('--start', type=int, default=0)
parser.add_argument('--step', type=int, default=1)
args = parser.parse_args()
if args.history_units is not None and (not args.navigate or args.pin_after is not None or
                                       not 0 <= args.history_units <= 4_000_000):
    parser.error('--history-units needs --navigate without --pin-after and 0 to 4000000 units')
if args.gc_snapshots:
    args.trace_memory = True
if args.ppm_stdin and (not args.complete or args.resume_at is not None):
    parser.error('--ppm-stdin requires --complete from the first page')
if args.pin_after is not None and (not args.navigate or args.pin_after < 1):
    parser.error('--pin-after requires --navigate and a positive request number')
if args.trusted_job and not (args.complete or args.navigate):
    parser.error('--trusted-job requires --complete or --navigate')
if args.complete:
    args.navigate = True
    if not args.cases:
        parser.error('--complete requires --cases')
rows = [line.split() for line in Path('72.tsv').read_text().splitlines()]


if args.cases:
    jobs = [tuple(map(int, line.split())) for line in args.cases.read_text().splitlines() if line.strip()]
    if not jobs or any(len(job)!=2 or not 0<=job[0]<len(rows) or job[1]<1 for job in jobs):
        parser.error('Invalid document or page')
    if args.complete:
        counts = {}
        previous = None
        for index, number in jobs:
            if number != counts.get(index, 0)+1 or (number>1 and index!=previous):
                parser.error('Expected contiguous pages from page 1')
            counts[index] = number
            previous = index
else:
    jobs = [(i,1) for i in args.indices or range(args.start,len(rows),args.step)]


if args.resume_at is not None:
    if (not args.complete or len({i for i, _ in jobs}) != 1
            or not 1 <= args.resume_at <= len(jobs)):
        parser.error('--resume-at requires an existing page in one complete job')
    # Print the suffix only. The first request replays the original program.
    # Combine with the audited prefix before verifying complete coverage.
    jobs = jobs[args.resume_at-1:]
if args.pin_after is not None and args.pin_after > len(jobs):
    parser.error('Checkpoint request exceeds trace length')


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


class Frames:
    def __init__(self):
        self.lock = Lock()
        self.completed = 0

    def send(self, handler, ordinal, w, h):
        with self.lock:
            stream = sys.stdin.buffer
            if ordinal != self.completed or stream.readline(32).strip() != b'P6':
                handler.send_error(400, 'Unexpected frame')
                return
            dimensions = stream.readline(256)
            while dimensions.startswith(b'#'):
                dimensions = stream.readline(256)
            if dimensions.split() != [str(w).encode(), str(h).encode()] or stream.readline(32).strip() != b'255':
                handler.send_error(400, 'Invalid device dimensions or depth')
                return
            remaining = 3*w*h
            handler.send_response(200)
            handler.send_header('Content-Length', str(remaining))
            handler.end_headers()
            while remaining:
                chunk = stream.read(min(remaining, 262144))
                if not chunk:
                    raise EOFError('Short PPM reference')
                handler.wfile.write(chunk)
                remaining -= len(chunk)
            self.completed += 1


frames = Frames()


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def do_GET(self):
        mime = 'application/octet-stream'
        if self.path == '/':
            data, mime = b'<html></html>', 'text/html'
        elif self.path == '/navigation.js':
            data = (Path(__file__).resolve().parents[1] / 'browser/navigation.js').read_bytes()
            mime = 'text/javascript'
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
                if args.ppm_stdin:
                    frames.send(self, int(self.path[2:]), extent(width), extent(height))
                    return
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
    flags = []
    if args.trace_memory:
        args.measure = True
        flags.append('--enable-precise-memory-info')
    js_flags = ['--max-semi-space-size=4', '--optimize-for-size'] if args.compact_v8 else []
    if args.old_space_mib is not None:
        if args.old_space_mib < 1:
            parser.error('Invalid old-space size')
        js_flags.append(f'--max-old-space-size={args.old_space_mib}')
    if js_flags:
        flags.append('--js-flags='+' '.join(js_flags))
    browser = pw.chromium.launch(executable_path=os.getenv('CHROME_BIN'), args=flags)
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
        if args.history_units is not None:
            page.evaluate("""async units => {
                const {createRasterNavigator}=await import('/navigation.js')
                window.historyUnits=units
                window.createNavigator=createRasterNavigator
            }""", args.history_units)
        return page

    page = None
    active = None
    failures = 0
    per_document = args.navigate or args.replay
    for ordinal, (n, number) in enumerate(jobs):
        if page is None or (not per_document and ordinal % 30 == 0) or (per_document and active!=n):
            if page:
                page.close()
            page = fresh_page()
            if args.gc_snapshots:
                session = page.context.new_cdp_session(page)
            active = None
        filename, x, y, width, height = rows[n]
        try:
            result = page.evaluate(r"""async ([n,x,y,w,h,budget,rows,number,navigate,opened,trusted,pin,last,hashes])=>{
                const source=opened?null:((x||y)?(-x)+' '+(-y)+' translate\n':'')+await binary('/s'+n)
                const start=performance.now()
                let navigation='standalone'
                if(navigate){
                    if(!opened)(trusted?mod.openTrustedRasterJob:mod.openRasterJob)(source,budget,w,h,600)
                    if(!opened && window.createNavigator)window.nav=createNavigator(mod,historyUnits)
                    const status=window.nav?nav.select(number):mod.selectRasterPage(number)
                    navigation=['start','resume','repeat','restore'][status]
                    if(pin && !mod.pinRasterPage(4000000))throw Error('Checkpoint unavailable')
                }else if(number===1)mod.openFirstRaster(source,budget,w,h,600)
                else mod.openRasterPage(source,budget,w,h,600,number)
                let ms=performance.now()-start,error=0,ink=0,mass=0,reader,chunk,offset=0
                const openMs=ms
                const band=Math.min(rows,Math.floor(4000000/w))
                const digests=hashes ? new Uint8Array(32*Math.ceil(h/band)) : null
                const size=4*w*Math.min(h,band)
                if(!opened || window.rgbaBand?.length!==size)window.rgbaBand=new Uint8Array(size)
                const buffer=window.rgbaBand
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
                    if(digests){
                        const digest=await crypto.subtle.digest('SHA-256',raw)
                        digests.set(new Uint8Array(digest),32*(top/band))
                    }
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
                if(last && !mod.finishRasterJob())throw Error('Unexpected extra page')
                if(!navigate)mod.clearRasterPage()
                const mae=error/(w*h*3*255)
                // Relative error is undefined on blank references. Keep the nonblank gate.
                const result={navigation,ms,openMs,bandMs:ms-openMs,mae,inkError:ink ? error/ink : null,
                    mass,pass:ink>0 && mae<=.02 && error<=ink*.2 && mass>0}
                if(ink===0)result.blankReference=true
                if(digests){
                    const hash=await crypto.subtle.digest('SHA-256',digests)
                    result.sha=Array.from(new Uint8Array(hash),b=>b.toString(16).padStart(2,'0')).join('')
                }
                return result
            }""", [ordinal, int(x), int(y), extent(width), extent(height), args.budget, args.rows, number, args.navigate, args.navigate and active==n, args.trusted_job, ordinal+1==args.pin_after,
                   args.complete and (ordinal+1==len(jobs) or jobs[ordinal+1][0]!=n), args.pixel_hashes])
            active = n
        except Exception as exc:
            result = {'pass': False, 'error': str(exc).splitlines()[0][:160]}
            active = None
            if page.is_closed() or 'crashed' in str(exc):
                page = None
        if args.trace_memory and 'error' not in result:
            if args.gc_snapshots:
                result['heapBeforeGc'] = session.send('Runtime.getHeapUsage')
                session.send('HeapProfiler.collectGarbage')
                result['heapAfterGc'] = session.send('Runtime.getHeapUsage')
            # Snapshot outside the timed interval. Process exits can race the scan.
            try:
                tree = [peaks.root, *peaks.root.children(recursive=True)]
                result['pssBytes'] = sum(proc.memory_full_info().pss for proc in tree)
            except (psutil.Error, OSError):
                result['pssBytes'] = None
            result['jsHeapBytes'] = page.evaluate('performance.memory?.usedJSHeapSize ?? null')
        failures += not result['pass']
        print(json.dumps({'index': n, 'file': filename, 'page': number, **result}), flush=True)
        if args.complete and 'error' in result:
            # A failed job cannot validate continuity by silently replaying.
            break
    if args.navigate and page is not None:
        page.evaluate('mod.clearRasterPage()')
    if args.measure:
        peaks.__exit__()
    browser.close()
    server.shutdown()

if args.ppm_stdin:
    with frames.lock:
        if frames.completed != len(jobs) or sys.stdin.buffer.read(1):
            raise SystemExit('Missing or excess Ghostscript output')
if args.complete and failures:
    raise SystemExit(f'{failures} failed page comparisons')
