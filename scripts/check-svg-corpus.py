"""Trusted combined first-page manifest. Compare standalone SVG files through the same Chromium rasterizer."""
from pathlib import Path
from http.server import BaseHTTPRequestHandler,ThreadingHTTPServer
from threading import Thread
from playwright.sync_api import sync_playwright
import hashlib,sys,os,json,subprocess,re

modules=Path(sys.argv[1])
rows=[s.split() for s in Path('72.tsv').read_text().splitlines()]
if len(rows)!=1250 or len(set(r[0] for r in rows))!=1250:raise ValueError('Expected 1250 distinct files')
def device(i):
    name,x,y,w,h=rows[i]
    return Path(name),int(x),int(y),(int(w)*25+2)//3,(int(h)*25+2)//3

class Handler(BaseHTTPRequestHandler):
    def log_message(self,*args):pass
    def headers_for(self,mime,n,zipped=False):
        self.send_response(200)
        self.send_header('Content-Type',mime)
        if zipped:self.send_header('Content-Encoding','gzip')
        self.send_header('Content-Length',str(n))
        self.end_headers()
    def reference(self,i):
        path,x,y,w,h=device(i)
        cmd=['prlimit','--as=1000000000','--cpu=90','--','gs','-q','-dSAFER','-dBATCH','-dNOPAUSE',
             '-dFIXEDMEDIA','-dFirstPage=1','-dLastPage=1','-dNumRenderingThreads=1','-sDEVICE=ppmraw',
             '-dGraphicsAlphaBits=4','-dTextAlphaBits=4','-r600',f'-g{w}x{h}','-sOutputFile=-',
             '-sstdout=%stderr','-c',f'{-x} {-y} translate','-f',str(path.resolve()),'-c','showpage']
        with subprocess.Popen(cmd,stdout=subprocess.PIPE,stdin=subprocess.DEVNULL) as proc:
            try:
                f=proc.stdout
                if f.readline(32).strip()!=b'P6':raise ValueError('Missing P6')
                size=f.readline(256)
                while size.startswith(b'#'):size=f.readline(256)
                if list(map(int,size.split()))!=[w,h] or f.readline(32).strip()!=b'255':raise ValueError('Bad geometry')
                left=w*h*3
                self.headers_for('application/octet-stream',left)
                while left:
                    chunk=f.read(min(262144,left))
                    if not chunk:raise EOFError('Short PPM')
                    left-=len(chunk)
                    if not left and (f.read(1) or proc.wait()):raise ValueError('Extra frame or GS failure')
                    self.wfile.write(chunk)
            finally:
                if proc.poll() is None:proc.kill()
    def do_GET(self):
        key=self.path[1:]
        mime='application/octet-stream'
        if not key:
            data=b'<html></html>';mime='text/html'
        elif key in ('postscript.js','classes.wasm-runtime.js','postscript.wasm'):
            data=(modules/key).read_bytes()
            mime='application/wasm' if key.endswith('.wasm') else 'text/javascript'
        elif key in ('faces.bin','cmyk21.bin'):data=Path(key).read_bytes()
        elif re.fullmatch('[jrs][0-9]+',key):
            i=int(key[1:])
            if key[0]=='r':return self.reference(i)
            p=Path(f'jvm-svg/{i}.gz') if key[0]=='j' else device(i)[0]
            if not p.is_file():return self.send_error(404)
            data=p.read_bytes()
        else:return self.send_error(404)
        self.headers_for(mime,len(data),key.startswith('j'))
        self.wfile.write(data)

init="""async ()=>{
    window.binary=async path=>{
        const a=new Uint8Array(await (await fetch(path)).arrayBuffer())
        let s=''
        for(let i=0;i<a.length;i+=8192)s+=String.fromCharCode(...a.subarray(i,i+8192))
        return s
    }
    await import('/classes.wasm-runtime.js')
    window.engines={java:null,js:await import('/postscript.js'),wasm:(await TeaVM.wasmGC.load('/postscript.wasm')).exports}
    for(const vm of [engines.js,engines.wasm]){
        vm.setRasterFonts(await binary('/faces.bin'))
        vm.setRasterCmyk(21,await binary('/cmyk21.bin'))
    }
}"""
check=r"""async ([i,x,y,w,h])=>{
    const images=[],result={},source=((x||y)?(-x)+' '+(-y)+' translate\n':'')+await binary('/s'+i)
    for(const [name,vm] of Object.entries(engines)){
        try {
            let svg
            if(vm){
                try{ vm.openFirstRaster(source,120000000,w,h,600);svg=vm.selectedSvg() }
                finally{ vm.clearRasterPage() }
            }else{
                const r=await fetch('/j'+i)
                if(!r.ok)throw Error('Missing JVM SVG')
                svg=await r.text()
            }
            if(!svg.startsWith('<svg ')||!svg.endsWith('</svg>'))throw Error('Invalid SVG')
            // Identical standalone SVGs have the same pixels in the same rasterizer.
            const match=images.find(entry=>entry.svg===svg)
            if(match){match.names.push(name);continue}
            const img=new Image()
            img.src=URL.createObjectURL(new Blob([svg],{type:'image/svg+xml'}))
            try{await img.decode()}finally{URL.revokeObjectURL(img.src)}
            images.push({names:[name],img,error:0,mass:0,svg,bytes:new Blob([svg]).size})
        }catch(e){result[name]={pass:false,error:String(e).slice(0,200)}}
    }
    for(const entry of images)delete entry.svg
    const canvas=document.createElement('canvas'),rows=Math.min(192,h)
    canvas.width=w;canvas.height=rows
    const ctx=canvas.getContext('2d',{willReadFrequently:true})
    const response=await fetch('/r'+i)
    if(!response.ok)throw Error('Reference failed')
    const reader=response.body.getReader(),ref=new Uint8Array(w*rows*3)
    let ink=0,chunk,off=0
    for(let top=0;top<h;top+=rows){
        const n=Math.min(rows,h-top),length=w*n*3
        for(let pos=0;pos<length;){
            if(!chunk||off===chunk.length){
                chunk=(await reader.read()).value;off=0
                if(!chunk)throw Error('Short reference')
            }
            const take=Math.min(length-pos,chunk.length-off)
            ref.set(chunk.subarray(off,off+take),pos);off+=take;pos+=take
        }
        for(let j=0;j<length;j++)ink+=255-ref[j]
        for(const entry of images){
            ctx.fillStyle='white';ctx.fillRect(0,0,w,n)
            ctx.drawImage(entry.img,0,-top,w,h)
            const a=ctx.getImageData(0,0,w,n).data
            let mass=0,error=0
            for(let j=0,k=0;j<length;j+=3,k+=4){
                mass+=765-a[k]-a[k+1]-a[k+2]
                error+=Math.abs(a[k]-ref[j])+Math.abs(a[k+1]-ref[j+1])+Math.abs(a[k+2]-ref[j+2])
            }
            entry.error+=error;entry.mass+=mass
        }
    }
    if(off!==chunk.length || !(await reader.read()).done)throw Error('Extra reference')
    for(const {names,error,mass,bytes} of images){
        const mae=error/(w*h*765)
        for(const name of names)result[name]={mae,errorSum:error,ink,sharedWith:names,inkError:ink?error/ink:null,mass,bytes,pass:ink>0&&mass>0&&mae<=.02&&error<=ink*.2}
    }
    return result
}"""
with ThreadingHTTPServer(('127.0.0.1',0),Handler) as server,sync_playwright() as pw:
    Thread(target=server.serve_forever,daemon=True).start()
    browser=pw.chromium.launch(executable_path=os.getenv('CHROME_BIN'),args=['--js-flags=--max-old-space-size=256 --max-semi-space-size=4'])
    page=None
    for i in map(int,sys.argv[2:]) if len(sys.argv)>2 else range(len(rows)):
        path,x,y,w,h=device(i)
        try:
            if hashlib.sha256(path.read_bytes()).hexdigest()!=path.name:raise ValueError('Wrong source')
            if page is None or i%16==0:
                if page:page.close()
                page=browser.new_page()
                page.goto('http://127.0.0.1:%d/'%server.server_port)
                page.evaluate(init)
            data=page.evaluate(check,[i,x,y,w,h])
        except Exception as exc:
            data={k:dict(error=str(exc)[:180],**{'pass':False}) for k in ('java','js','wasm')}
            if page:
                try:page.close()
                except Exception:pass
            page=None
        print(json.dumps(dict(index=i,file=str(path),page=1,width=w,height=h,**data)),flush=True)
    browser.close()
    server.shutdown()
