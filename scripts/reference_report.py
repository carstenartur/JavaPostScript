# SPDX-License-Identifier: MIT
"""Render a self-contained, searchable review index with commit-pinned source links."""
import argparse
import csv
from html import escape
import re
import sys

from reference_links import ROOT, validate

PLRM = 'https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf'


def link(path, label):
    return f'<a href="{escape(path)}" target="_blank" rel="noopener noreferrer">{escape(label)}</a>'


def report(revision):
    if not re.fullmatch('[0-9a-f]{40}', revision):
        raise ValueError('Supply the full commit SHA for this checkout')
    rows, mapping, locations = validate()
    with (ROOT / 'conformance/level12-bindings.tsv').open(encoding='utf-8') as stream:
        pages = {'language.' + item['name']: int(item['detail_page'])
                 for item in csv.DictReader(stream, delimiter='\t') if item['detail_page'].isdigit()}
    examples = {}
    for path in ('src/browser/test/programs.tsv', 'src/browser/test/graphics.tsv'):
        with (ROOT / path).open(encoding='utf-8') as stream:
            for line, row in enumerate(csv.DictReader(stream, delimiter='\t'), 2):
                examples[row['id']] = f'{path}#L{line}'
    yield HEADER.replace('@REVISION@', revision).replace('@TOTAL@', str(len(rows)))
    for (name, level), (_, section, _, decision, doc, _, tests) in sorted(rows.items()):
        title = 'PLRM §' + section
        if name in pages:
            page = pages[name]
            reference = link(f'{PLRM}#page={page + 14}', f'{title}, p. {page}')
        else:
            reference = link(PLRM, title)
        review = link('conformance/' + doc, doc) if doc != '-' else link('conformance/remaining.md', 'Open questions')
        code = [link(locations[c], c + '.java') for c in mapping.get(doc, [])]
        programs = [link(examples[t], t) for t in tests.split(',') if t != '-']
        yield (f'<details data-level="{escape(level)}" data-status="{escape(decision)}">'
               f'<summary><strong>{escape(name)}</strong> <span>Level {escape(level)}</span> '
               f'<b>{escape(decision)}</b></summary><div>{reference} · {review}')
        if code:
            yield '<h3>Source files covered by this review</h3>' + ' · '.join(code)
        if programs:
            yield '<h3>Programs for this requirement</h3>' + ' · '.join(programs)
        yield '</div></details>'
    notice = (ROOT / 'NOTICE').read_text(encoding='utf-8').splitlines()[0]
    yield '<footer><p>' + escape(notice) + '</p></footer>'
    yield FOOTER


HEADER = """<!doctype html>
<html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>Language review | JavaPostScript</title>
<base href="https://github.com/carstenartur/JavaPostScript/blob/@REVISION@/">
<style>
*{box-sizing:border-box}body{max-width:60rem;margin:auto;padding:1rem;font:1rem/1.55 system-ui;color:#162f42}
[hidden]{display:none}h1{line-height:1.15}h3{margin:.75rem 0 0;font-size:1rem}a{color:#085790;text-underline-offset:.18em}
code,details{overflow-wrap:anywhere}form{background:#e5f3f6;padding:.75rem;position:sticky;top:0;display:flex;
align-items:end;gap:.5rem;flex-wrap:wrap}label:first-child{flex:1 1 11rem}input,select{display:block;
width:100%;padding:.4rem;font:inherit;border:1px solid #667b86;border-radius:.2rem;background:white;color:inherit}
summary{cursor:pointer;padding:.7rem 0}details{border-bottom:1px solid #d5dee0}summary span{margin:0 .6rem}
b{color:#00634c}[data-status=open] b{color:#9e3100}[data-status=unavailable] b{color:#705800}
details div{padding:0 1rem 1rem}details[open]{background:#f3f9fa}output{padding:.4rem}
@media(max-width:40rem){form{position:static}label:first-child{flex-basis:100%}summary strong{display:block}}
</style>
<main><h1>JavaPostScript language review</h1>
<p>Source revision <code>@REVISION@</code></p>
<p>Open a requirement to inspect the PLRM reference, implementation and tests. Source files are grouped
by review. Test links identify individual program rows. A verified row covers the documented scope.
This index records decisions and does not execute tests or certify the interpreter.</p>
<p>Search works offline. Opening links requires a connection.
<a href="conformance/level12.md">Reference method</a> · <a href="CLEANROOM.md">Provenance</a> ·
<a href="NOTICE">Command list notice</a></p>
<form hidden><label>Requirement, source or test<input type="search" placeholder="copypage"></label>
<label>Profile<select><option value="">All levels</option><option>1</option><option>2</option><option>3</option></select></label>
<label>Decision<select><option value="">All decisions</option><option>open</option><option>unavailable</option>
<option>verified</option></select></label><output aria-live="polite">@TOTAL@ rows</output></form>"""

FOOTER = """</main>
<script>
const form=document.querySelector('form'), [query,profile,statusFilter,count]=form.elements;
const entries=Array.from(document.querySelectorAll('details'), row=>[row,row.textContent.toLowerCase()]);
function filter(){
  const term=query.value.trim().toLowerCase();
  let n=0;
  for(const [row,text] of entries){
    row.hidden=!!((profile.value && row.dataset.level!==profile.value) ||
      (statusFilter.value && row.dataset.status!==statusFilter.value) || !text.includes(term));
    if(!row.hidden)n++;
  }
  count.value=n+' / '+entries.length;
}
form.onsubmit=event=>event.preventDefault();
form.oninput=filter;
form.hidden=false;
filter();
</script></html>"""


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('revision', help='Full git revision of the clean checkout')
    sys.stdout.buffer.write(('\n'.join(report(parser.parse_args().revision)) + '\n').encode('utf-8'))
