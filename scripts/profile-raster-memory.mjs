// Diagnostic only. No timing claims or reference validation. Run each mode
// in a fresh Node process with --expose-gc and identical V8 memory flags.
import { readFileSync } from 'node:fs'
import { createHash } from 'node:crypto'
import { pathToFileURL } from 'node:url'
const [modulePath, mode, count] = process.argv.slice(2)
const pages = Number(count)
if (!global.gc || !['select','repeat','render'].includes(mode) ||
    !Number.isSafeInteger(pages) || pages < 1 || pages > 1089)
    throw Error('Expected --expose-gc, module, select|repeat|render and 1..1089')
const sourcePath = readFileSync('72.tsv','utf8').split(/\r?\n/)[1000].split(/\s+/)[0]
const source = readFileSync(sourcePath)
if (createHash('sha256').update(source).digest('hex') !== sourcePath.split('/').pop())
    throw Error('Input digest mismatch')
const vm = await import(pathToFileURL(modulePath))
vm.setRasterFonts(readFileSync('faces.bin','latin1'))
vm.setRasterCmyk(21,readFileSync('cmyk21.bin','latin1'))
const w=5100, h=6600, rows=192, buffer=new Uint32Array(w*rows)
let written
function put(i,n,a,b,c,d,e,f,g,h) {
    buffer[i]=a; buffer[i+1]=b; buffer[i+2]=c; buffer[i+3]=d
    buffer[i+4]=e; buffer[i+5]=f; buffer[i+6]=g; buffer[i+7]=h
    written+=n
}
function snapshot(page) {
    const before=process.memoryUsage()
    global.gc()
    global.gc()
    const after=process.memoryUsage()
    console.log(JSON.stringify({mode,page,before,after}))
}
vm.openTrustedRasterJob(source.toString('latin1'),600000000,w,h,600)
for (let i=1;i<=pages;i++) {
    const repeat=mode==='repeat'
    const status=vm.selectRasterPage(repeat?1:i)
    if (status!==(i===1?0:repeat?2:1)) throw Error('Unexpected navigation')
    if (mode!=='select') for(let top=0;top<h;top+=rows) {
        const n=Math.min(rows,h-top)
        written=0
        vm.copyRasterBand(w,h,top,n,put)
        if(written!==n*w)throw Error('Missing pixels')
    }
    if(i===1 || i%25===0 || i===pages)snapshot(i)
}
vm.clearRasterPage()
snapshot('closed')
