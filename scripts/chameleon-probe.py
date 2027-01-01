"""Write a one-page Type 14 acceptance job for a trusted binary-capable interpreter.

Supply authorized raw master and descriptor payloads, excluding StartData wrappers.
The new output contains both original inputs. Keep it private and outside the
repository. This tool neither runs PostScript nor submits a print job. Run only
with trusted data and a binary-safe channel. Capture the interpreter's output
and page. Check for the final completion marker, compare the measured advance
at 100 pt and the glyph image with independently known values. A pre-existing
font name or resource key invalidates the probe.
"""
import argparse
import hashlib
import os
from pathlib import Path
import re


def ps_name(value):
    if not re.fullmatch(r'[A-Za-z0-9._+-]{1,127}', value):
        raise argparse.ArgumentTypeError('expected a simple ASCII PostScript name without /')
    return value


def payload(path):
    if not path.is_file():
        raise ValueError(f'expected a regular file: {path}')
    with path.open('rb') as source:
        data = source.read(64 * 1024 * 1024 + 1)
    if not 0 < len(data) <= 64 * 1024 * 1024:
        raise ValueError('each payload must be nonempty and at most 64 MiB')
    return data


def font_set(out, key, data, master=None):
    # PLRM 3rd ed. sections 5.8.1 and 8.2. The first byte after LF belongs
    # to the payload, even when it is itself a space or line terminator.
    ref = f' /{master}' if master else ''
    command = f'/{key} {len(data)}{ref} StartData\n'.encode('ascii')
    out.write(b'/FontSetInit /ProcSet findresource begin\n')
    out.write(f'%%BeginData: {len(command) + len(data)} Binary Bytes\n'.encode('ascii'))
    out.write(command)
    out.write(data)
    out.write(b'\n%%EndData\n')


def write_job(out, args, master, descriptors):
    out.write(f"""%!PS-Adobe-3.0
%%LanguageLevel: 3
%%DocumentData: Binary
%%Pages: 1
%%EndComments
% Private probe. Contains original font data.
% Master SHA256 {hashlib.sha256(master).hexdigest()}
% Descriptors SHA256 {hashlib.sha256(descriptors).hexdigest()}
%%Page: 1 1
16 dict begin
/absent {{ resourcestatus {{ pop pop (Resource already present) = stop }} if }} def
/{args.master_key} /FontSet absent
/{args.descriptor_key} /FontSet absent
/{args.face} /Font absent
""".encode('ascii'))
    font_set(out, args.master_key, master)
    out.write(f'/{args.face} /Font absent\n'.encode('ascii'))
    font_set(out, args.descriptor_key, descriptors, args.master_key)
    out.write(f"""/{args.master_key} /FontSet findresource pop
/{args.descriptor_key} /FontSet findresource pop
/f /{args.face} /Font findresource def
f /FontType get 14 ne {{ (Unexpected type) = stop }} if
f /FontName get /{args.face} ne {{ (Unexpected face) = stop }} if
f /Private known {{ (Unexpected Private entry) = stop }} if
/g f /Encoding get {args.code} get def
g /.notdef eq {{ (Unmapped code) = stop }} if
f /CharStrings get g get type /integertype ne {{ (Expected glyph index) = stop }} if
product = version = revision = f /FontName get == g ==
f 100 scalefont setfont
/sample <{args.code:02X}> def
sample stringwidth (dx ) print exch = (dy ) print =
72 144 moveto sample show
showpage
(JPS Type 14 probe complete) =
end
%%EOF
""".encode('ascii'))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('master', type=Path)
    parser.add_argument('descriptors', type=Path)
    parser.add_argument('face', type=ps_name, help='expected new PostScript font name')
    parser.add_argument('output', type=Path, help='new private .ps file')
    parser.add_argument('--master-key', type=ps_name, default='JPSProbeMaster')
    parser.add_argument('--descriptor-key', type=ps_name, default='JPSProbeDescriptors')
    parser.add_argument('--code', type=int, default=65, help='encoded byte, 0 to 255 (default 65)')
    args = parser.parse_args()
    if args.master_key == args.descriptor_key or not 0 <= args.code <= 255:
        parser.error('use distinct resource keys and a byte code in range 0 to 255')
    try:
        master, descriptors = payload(args.master), payload(args.descriptors)
        with open(args.output, 'xb', opener=lambda path, flags: os.open(path, flags, 0o600)) as out:
            write_job(out, args, master, descriptors)
    except (ValueError, OSError) as exc:
        parser.error(str(exc))


if __name__ == '__main__':
    main()
