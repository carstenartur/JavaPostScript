# SPDX-License-Identifier: MIT
"""Map a local URW OTF directory to the PostScript names used by the raster API."""
import argparse
from pathlib import Path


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


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('directory', type=Path)
    parser.add_argument('output', type=Path)
    args = parser.parse_args()
    fonts = base_fonts(args.directory)
    if not fonts:
        parser.error('No URW Base 35 OTF fonts found')
    with args.output.open('xb') as stream:
        stream.write(fonts)


if __name__ == '__main__':
    main()
