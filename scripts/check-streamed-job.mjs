// Low-overhead regression for one trusted origin-zero job. Node 24, P6 frames on stdin.
// Use the actual browser module without a DOM. This does not measure Chromium.
import { readFileSync, readSync } from 'node:fs'
import { pathToFileURL } from 'node:url'
import { endianness } from 'node:os'
import { createHash } from 'node:crypto'

const [modulePath, casesPath] = process.argv.slice(2)
const cases = readFileSync(casesPath, 'utf8').trim().split(/\r?\n/).map(line => line.trim().split(/\s+/).map(Number))
const index = cases[0][0]
if (endianness() !== 'LE' || !Number.isSafeInteger(index) || index < 0 ||
    cases.some((row, i) => row.length !== 2 || row[0] !== index || row[1] !== i+1))
    throw Error('Expected little endian and one consecutive job starting at page 1')
const [file, ...box] = readFileSync('72.tsv', 'utf8').split(/\r?\n/)[index].trim().split(/\s+/)
const source = readFileSync(file)
const w=Math.ceil(Number(box[2])*25/3), h=Math.ceil(Number(box[3])*25/3), rows=192
if (box.length!==4 || box[0]!=='0' || box[1]!=='0' || !Number.isSafeInteger(w) ||
    !Number.isSafeInteger(h) || w<1 || h<1 || w>16384 || h>32768 || w*h>100000000 ||
    createHash('sha256').update(source).digest('hex') !== file.split('/').pop())
    throw Error('Invalid origin-zero input or digest')

const sleep = new Int32Array(new SharedArrayBuffer(4))
function read(buffer, offset, length) {
    for (;;) {
        try { return readSync(0, buffer, offset, length, null) }
        catch (e) {
            if (e.code !== 'EAGAIN') throw e
            Atomics.wait(sleep, 0, 0, 1)
        }
    }
}
function fill(buffer, size) {
    let pos = 0
    while (pos < size) {
        const n = read(buffer, pos, size-pos)
        if (!n) throw Error('Truncated reference')
        pos += n
    }
}
const ref = Buffer.allocUnsafe(3*w*rows)
function line() {
    let s = ''
    while (s.length < 4096) {
        fill(ref, 1)
        if (ref[0] === 10) return s
        s += String.fromCharCode(ref[0])
    }
    throw Error('Oversized PPM header')
}
const mod = await import(pathToFileURL(modulePath))
mod.setRasterFonts(readFileSync('faces.bin','latin1'))
mod.setRasterCmyk(21, readFileSync('cmyk21.bin','latin1'))
const pixels = new Uint8Array(4*w*rows)
const words = new Uint32Array(pixels.buffer)
let written
function write(i,len,a,b,c,d,e,f,g,h) {
    if (i !== written || len < 1 || len > 8) throw Error('Bad pixel range')
    words[i]=a; words[i+1]=b; words[i+2]=c; words[i+3]=d
    words[i+4]=e; words[i+5]=f; words[i+6]=g; words[i+7]=h
    written += len
}
function compare(page) {
    if (line() !== 'P6') throw Error('Missing P6 frame')
    let size = line()
    while (size.startsWith('#')) size = line()
    if (size !== w+' '+h || line() !== '255') throw Error('Invalid PPM geometry')
    const start = performance.now()
    if (page === 1) mod.openTrustedRasterJob(source.toString('latin1'),600000000,w,h,600)
    const nav = mod.selectRasterPage(page)
    if (nav !== (page === 1 ? 0 : 1)) throw Error('Lost continuity on page '+page)
    const openMs = performance.now()-start
    let bandMs=0, error=0, mass=0, ink=0
    for (let top=0; top<h; top+=rows) {
        const count=Math.min(rows,h-top), n=w*count
        written=0
        const before=performance.now()
        mod.copyRasterBand(w,h,top,count,write)
        bandMs+=performance.now()-before
        if (written !== n) throw Error('Incomplete band')
        fill(ref,3*n)
        for (let i=0,j=0; i<4*n; i+=4,j+=3) {
            const r=pixels[i], g=pixels[i+1], b=pixels[i+2]
            error+=Math.abs(r-ref[j])+Math.abs(g-ref[j+1])+Math.abs(b-ref[j+2])
            mass+=765-r-g-b
            ink+=765-ref[j]-ref[j+1]-ref[j+2]
        }
    }
    const mae=error/(w*h*3*255)
    const pass=ink>0 && mae<=.02 && error<=ink*.2 && mass>0
    console.log(JSON.stringify({index,file,page,navigation:nav?'resume':'start',openMs,bandMs,
        ms:openMs+bandMs,mae,inkError:ink?error/ink:null,mass,pass,rssBytes:process.memoryUsage.rss()}))
    return pass
}
let failures=0
for (const [,page] of cases) if (!compare(page)) failures++
if (!mod.finishRasterJob() || read(ref,0,1)) throw Error('Excess output')
mod.clearRasterPage()
console.error('Verified both end markers, failures:',failures)
process.exitCode=Number(failures>0)
