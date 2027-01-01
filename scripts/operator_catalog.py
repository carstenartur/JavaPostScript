# SPDX-License-Identifier: MIT
"""Join the checked profile matrix with current dispatch, review and example locations.

Run at build time against the same checkout as the debug engine. No network,
interpreter or external reference program is used. PLRM 3rd ed. §8.2 and
Appendix A supply the printed page / level facts. Glosses are original.
"""
import argparse
import csv
import json
from pathlib import Path
import re
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / 'src/main/java/io/github/carstenartur/postscript'
# Same §8.2 printed heading index as audit_level12.extract, for the later names.
LATER = {
    'GetHalftoneName': 599, 'GetPageDeviceName': 600, 'GetSubstituteCRD': 600,
    'StartData': 694, 'addglyph': 528, 'beginbfchar': 537, 'beginbfrange': 537,
    'begincidchar': 537, 'begincidrange': 537, 'begincmap': 537, 'begincodespacerange': 537,
    'beginnotdefchar': 538, 'beginnotdefrange': 538, 'beginrearrangedfont': 538,
    'beginusematrix': 538, 'cliprestore': 543, 'clipsave': 543, 'composefont': 545,
    'currentsmoothness': 563, 'currenttrapparams': 564, 'endbfchar': 577, 'endbfrange': 577,
    'endcidchar': 577, 'endcidrange': 578, 'endcmap': 578, 'endcodespacerange': 578,
    'endnotdefchar': 578, 'endnotdefrange': 579, 'endrearrangedfont': 579, 'endusematrix': 579,
    'findcolorrendering': 591, 'removeall': 644, 'removeglyphs': 644, 'setsmoothness': 682,
    'settrapparams': 685, 'settrapzone': 686, 'shfill': 689, 'usecmap': 712, 'usefont': 713
}
SPECIAL = {
    'exch': ('OperandStack', 'void exchange('), 'dup': ('OperandStack', 'void duplicate('),
    'index': ('OperandStack', 'void index('), 'roll': ('OperandStack', 'void roll('),
    '$error': ('ErrorHandling', 'put("$error"'), 'errordict': ('ErrorHandling', 'put("errordict"'),
    'StandardEncoding': ('EncodingVectors', 'install(state,"StandardEncoding"'),
    'UserObjects': ('ObjectOperators', 'putDictionary(state.user,"UserObjects"'),
    'GlobalFontDirectory': ('Interpreter', 'put("GlobalFontDirectory"'),
    'SharedFontDirectory': ('Interpreter', 'put("SharedFontDirectory"'),
    'shareddict': ('Interpreter', 'put("shareddict"'),
    'GetPageDeviceName': ('RenderingIntent', 'put("GetPageDeviceName"'),
    'GetHalftoneName': ('RenderingIntent', 'put("GetHalftoneName"'),
    'GetSubstituteCRD': ('RenderingIntent', 'put("GetSubstituteCRD"'),
    'eexec': ('FontPrograms', 'void execute(int depth)'),
    'execform': ('FormOperator', 'void execute(int depth)'),
    'addglyph': ('CMapOperators', 'void bitmapOperator('),
    'removeall': ('CMapOperators', 'void bitmapOperator('),
    'removeglyphs': ('CMapOperators', 'void bitmapOperator('),
    'ProcSet.CIDInit.StartData': ('CMapOperators', 'void startCidData('),
    'ProcSet.FontSetInit.StartData': ('FontSetLoader', 'void startData(')
}


def read(name):
    with (ROOT / name).open(encoding='utf-8', newline='') as stream:
        yield from csv.DictReader(stream, delimiter='\t')


def cases(text, start):
    """Prefer the most specific branch over a group delegated to another method."""
    pattern = re.compile(r'^ +case\s+([A-Z][A-Z_0-9]*(?:,\s*[A-Z][A-Z_0-9]*)*)\s*->', re.M)
    result = {}
    for match in pattern.finditer(text, start):
        labels = re.split(r',\s*', match[1])
        for opcode in labels:
            if opcode not in result or len(labels) < result[opcode][0]:
                result[opcode] = (len(labels), match)
    return {opcode: match for opcode, (_, match) in result.items()}


def dispatch():
    text = (JAVA / 'Interpreter.java').read_text(encoding='utf-8')
    codes = {word: opcode for opcode, word in re.findall(
        r'\b([A-Z][A-Z_0-9]*)\("([^"]+)"\)', text.split('enum Opcode')[1].split('UNKNOWN("")')[0])}
    # Restrict the search to actual opcode dispatch in the interpreter.
    # An unrelated case such as CalculatorFunction.EXCH is not a VM target.
    dispatcher = cases(text, text.index('void operatorBody('))
    fields = {name: kind for kind, name in re.findall(r'final (\w+) (\w+)\s*=\s*new ', text)}
    delegated, result = {}, {}
    for name, opcode in codes.items():
        if opcode not in dispatcher:
            continue
        owner, site = 'Interpreter', dispatcher[opcode]
        call = re.match(r'\s*(\w+)\.execute\(opcode\b', text[site.end():])
        if call:
            target = fields[call[1]]
            if target not in delegated:
                body = (JAVA / (target + '.java')).read_text(encoding='utf-8')
                delegated[target] = cases(body, body.index('void execute(Opcode'))
            if opcode in delegated[target]:
                owner, site = target, delegated[target][opcode]
        result[name] = [owner, site.string.count('\n', 0, site.start()) + 1]
    for key, (owner, needle) in SPECIAL.items():
        lines = (JAVA / (owner + '.java')).read_text(encoding='utf-8').splitlines()
        line, = [i for i, row in enumerate(lines, 1) if needle in row]
        result[key] = [owner, line]
    return result


def build():
    pages = {r['name']: int(r['detail_page']) for r in read('conformance/level12-bindings.tsv')}
    pages.update(LATER)
    sites = dispatch()
    reviews = {(r['id'], r['level']): r for r in read('conformance/reviews.tsv')}
    tests = {row['id']: [stem, line] for stem in ('programs', 'graphics')
             for line, row in enumerate(read(f'src/browser/test/{stem}.tsv'), 2)}
    result = []
    for r in read('docs/language-levels.tsv'):
        name, level, scope = r['name'], r['level'], r['scope']
        key = (scope if scope.startswith('ProcSet.') else 'language') + '.' + name
        entry = dict(name=name, level=int(level) if level != '-' else 0, scope=scope)
        if level != '-':
            entry['page'] = pages[name]
            review = reviews[key, level]
            entry['review'] = review['report']
            first = review['tests'].split(',')[0]
            if not (re.fullmatch(r'[\w-]+\.md', entry['review']) and re.fullmatch(r'[\w.-]+', first)):
                raise SystemExit('Unsafe link metadata for ' + key)
            entry['test'] = [first, *tests[first]]
        site = sites.get(key, sites.get(name))
        if not site:
            raise SystemExit('Missing Java operator site for ' + key)
        entry['java'] = site
        result.append(entry)
    return result


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('destination', nargs='?', type=Path)
    args = parser.parse_args()
    revision = subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=ROOT, text=True).strip()
    if not re.fullmatch('[a-f0-9]{40}', revision):
        raise SystemExit('Expected the commit being built')
    notice = (ROOT / 'NOTICE').read_text(encoding='utf-8').splitlines()[0]
    content = (f'//! {notice}\nexport const revision = "{revision}";\nexport const entries = '
               + json.dumps(build(), separators=(',', ':')) + ';\n')
    if args.destination:
        args.destination.write_text(content, encoding='utf-8')
    else:
        sys.stdout.buffer.write(content.encode('utf-8'))
