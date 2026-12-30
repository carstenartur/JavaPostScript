"""Measure job navigation and scans in a local Chromium browser with Playwright.

Run against a built demo/site and a trusted PostScript job. The input stays
local. Emit JSON lines without document contents. Measure from click to the
completed page status, then verify the canvas outside the timing interval.
"""
import argparse
import functools
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
import json
import math
import os
from pathlib import Path
import re
import threading
import time

from playwright.sync_api import sync_playwright


class Site(SimpleHTTPRequestHandler):
    def log_message(self, *args):
        pass


def measure(browser, url, args):
    page = browser.new_page(viewport={'width': 1300, 'height': 875})
    page.set_default_timeout(120_000)
    page.goto(url)
    status = page.locator('#jobStatus')
    status.filter(has_text='Page 1 ·').wait_for()
    page.locator('#settings summary').click()
    page.locator('#format').select_option(label=args.paper)
    page.locator('#jobFile').set_input_files(args.input)
    status.filter(has_text='Ready.').wait_for()
    if args.extended:
        # Opening a different file always clears its predecessor's trust flag.
        page.locator('#trusted').check()
        status.filter(has_text='Ready.').wait_for()
    seen = {}
    slow = []
    for number in args.pages:
        if seen:
            page.locator('#number').fill(str(number))
        start = time.perf_counter()
        page.locator('#go' if seen else '#preview').click()
        status.filter(has_text=re.compile(rf'^Page {number} ·|^No page |^No progress')).wait_for()
        ms = 1000 * (time.perf_counter() - start)
        if not status.inner_text().startswith(f'Page {number} ·'):
            raise SystemExit(f'Page {number} failed')
        digest = page.locator('#paper').evaluate("""async canvas => {
            const rgba = canvas.getContext('2d').getImageData(0,0,canvas.width,canvas.height).data;
            const hash = new Uint8Array(await crypto.subtle.digest('SHA-256',rgba));
            return Array.from(hash,b => b.toString(16).padStart(2,'0')).join('');
        }""")
        revisit = number in seen
        print(json.dumps(dict(page=number, ms=ms, revisit=revisit, sha=digest)), flush=True)
        if revisit and seen[number] != digest:
            raise SystemExit(f'Pixels changed on page {number}')
        if revisit and args.max_revisit_ms is not None and ms > args.max_revisit_ms:
            slow.append(number)
        seen[number] = digest
    if args.scan:
        start = time.perf_counter()
        page.locator('#scan').click()
        page.wait_for_function("""() => {
            const status = document.getElementById('jobStatus');
            if (status.classList.contains('error')) throw new Error('Scan failed');
            return status.textContent.includes('Scan complete');
        }""", timeout=300_000)
        ms = 1000 * (time.perf_counter() - start)
        print(json.dumps(dict(scan_ms=ms, counts=page.locator('#distribution').inner_text())), flush=True)
    if slow:
        raise SystemExit(f'Revisit time limit exceeded on pages {slow}')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('site', type=Path)
    parser.add_argument('input', type=Path)
    parser.add_argument('--paper', choices=('A4', 'Letter', 'A3'), default='A4')
    parser.add_argument('--extended', action='store_true', help='allow up to 600 million interpreter steps')
    parser.add_argument('--pages', type=int, nargs='+', default=[1, 2, 1])
    parser.add_argument('--scan', action='store_true')
    parser.add_argument('--max-revisit-ms', type=float)
    args = parser.parse_args()
    if args.pages[0] != 1 or any(n < 1 or n > 10000 for n in args.pages):
        parser.error('Start on page 1 and stay between 1 and 10000')
    if any(x == y for x, y in zip(args.pages, args.pages[1:])):
        parser.error('Each step must change pages')
    if args.max_revisit_ms is not None and (len(args.pages) == len(set(args.pages))
            or not math.isfinite(args.max_revisit_ms) or args.max_revisit_ms < 0):
        parser.error('Supply a nonnegative revisit limit and visit at least one page twice')
    if not (args.site / 'jobs.html').is_file() or not 0 < args.input.stat().st_size <= 10_000_000:
        parser.error('Expected a built site and a job of 1 to 10,000,000 bytes')
    handler = functools.partial(Site, directory=args.site)
    with ThreadingHTTPServer(('127.0.0.1', 0), handler) as server, sync_playwright() as pw:
        threading.Thread(target=server.serve_forever, daemon=True).start()
        try:
            flags = ['--disable-gpu', '--js-flags=--max-semi-space-size=4 --max-old-space-size=256']
            with pw.chromium.launch(executable_path=os.getenv('CHROME_BIN'), args=flags) as browser:
                measure(browser, f'http://127.0.0.1:{server.server_port}/jobs.html', args)
        finally:
            server.shutdown()


if __name__ == '__main__':
    main()
