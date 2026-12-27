"""Verify an existing GitHub release, sign Central files and optionally stage them."""
import argparse
import base64
from datetime import datetime, timezone
import hashlib
import io
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile
import time
import urllib.request
from xml.etree import ElementTree as ET
from zipfile import ZipFile, ZIP_DEFLATED

API = 'https://central.sonatype.com/api/v1/publisher/'
GROUP = 'io.github.carstenartur'
ARTIFACT = 'java-postscript'
PLUGINS = ('java-postscript-fop', 'java-postscript-imageio')
SUFFIXES = ('.jar', '-sources.jar', '-javadoc.jar', '.pom')


def check(condition, message):
    if not condition:
        raise SystemExit(message)


def validate(name, data, suffix, module, version):
    if suffix == '.pom':
        pom = ET.fromstring(data)
        for key, value in [('groupId', GROUP), ('artifactId', module), ('version', version)]:
            check(pom.findtext('{*}' + key) == value, 'Invalid ' + key)
        for path in ('name', 'description', 'url', 'licenses/license/name',
                     'licenses/license/url', 'developers/developer/name', 'scm/connection', 'scm/url'):
            check(pom.findtext('{*}' + path.replace('/', '/{*}')), 'Missing ' + path)
    else:
        with ZipFile(io.BytesIO(data)) as jar:
            expected = {'.jar': '.class', '-sources.jar': '.java', '-javadoc.jar': 'index.html'}
            check(any(n.endswith(expected[suffix]) for n in jar.namelist()), 'Invalid ' + name)
            check(jar.testzip() is None, 'Corrupt ' + name)


def artifacts(archive, version, digest, repository):
    check(re.fullmatch(r'\d+\.\d+\.\d+(?:-alpha\.\d+)?', version), 'Invalid release version')
    check(hashlib.sha256(archive.read_bytes()).hexdigest() == digest, 'Release digest mismatch')
    with ZipFile(archive) as release:
        check(len(release.namelist()) == len(set(release.namelist())), 'Duplicate ZIP entries')
        check(sum(item.file_size for item in release.infolist()) < 128_000_000, 'Oversized release')
        manifest = release.read('SHA256SUMS').decode().splitlines()
        for module in (ARTIFACT, *PLUGINS):
            directory = Path(GROUP.replace('.', '/')) / module / version
            for suffix in SUFFIXES:
                name = f'{module}-{version}{suffix}'
                if module == ARTIFACT or suffix == '.jar':
                    data = release.read(name)
                    check(f'{hashlib.sha256(data).hexdigest()}  {name}' in manifest, 'Bad checksum for ' + name)
                if module in PLUGINS:
                    path = repository / directory / name
                    plugin_data = path.read_bytes()
                    check(hashlib.sha256(plugin_data).hexdigest() == Path(str(path) + '.sha256').read_text().strip(),
                          'Bad plugin checksum for ' + name)
                    if suffix == '.jar':
                        check(plugin_data == data, 'Plugin differs from GitHub release')
                    data = plugin_data
                validate(name, data, suffix, module, version)
                yield directory / name, data


def bundle(args):
    files = dict(artifacts(args.archive, args.version, args.digest, args.repository))
    check(len(files) == 12, 'Expected three complete Maven coordinates')
    with tempfile.TemporaryDirectory() as tmp:
        home = Path(tmp)
        gpg = ['gpg', '--homedir', tmp, '--batch', '--no-tty']
        if args.stage:
            key = os.environ.pop('CENTRAL_GPG_KEY')
            password = os.environ.pop('CENTRAL_GPG_PASSPHRASE')
            signer = os.environ['CENTRAL_GPG_FINGERPRINT']
            check(re.fullmatch('[A-Fa-f0-9]{40,64}', signer) and password, 'Missing signing configuration')
            subprocess.run(gpg + ['--import'], input=key.encode(), check=True)
        else:
            signer = 'rehearsal@example.invalid'
            password = ''
            subprocess.run(gpg + ['--pinentry-mode', 'loopback', '--passphrase', '',
                                  '--quick-generate-key', signer, 'rsa2048', 'sign', '1d'], check=True)
        output = home / 'central.zip'
        with ZipFile(output, 'w', compression=ZIP_DEFLATED) as z:
            for entry, data in files.items():
                name = entry.name
                prefix = entry.parent.as_posix() + "/"
                file = home / name
                file.write_bytes(data)
                subprocess.run(gpg + ['--pinentry-mode', 'loopback', '--passphrase-fd', '0',
                                      '--local-user', signer, '--armor', '--detach-sign', str(file)],
                               input=(password + '\n').encode(), check=True)
                signature = home / (name + '.asc')
                subprocess.run(gpg + ['--verify', str(signature), str(file)], check=True)
                z.write(signature, prefix + signature.name)
                z.write(file, prefix + name)
                for alg in ('md5', 'sha1', 'sha256', 'sha512'):
                    z.writestr(prefix + name + '.' + alg, hashlib.new(alg, data, usedforsecurity=False).hexdigest())
        with ZipFile(output) as z:
            check(len(set(z.namelist())) == 72 and z.testzip() is None, 'Invalid Central archive')
        print('Verified twelve signatures and 48 checksums')
        return output.read_bytes()


def stage(data, username, password):
    token = base64.b64encode(f'{username}:{password}'.encode()).decode()
    boundary = os.urandom(24).hex()
    payload = (f'--{boundary}\r\nContent-Disposition: form-data; name="bundle"; filename="central.zip"\r\n'
               'Content-Type: application/zip\r\n\r\n').encode() + data + f'\r\n--{boundary}--\r\n'.encode()

    def post(path, body=b'', content_type='application/json'):
        req = urllib.request.Request(API + path, data=body, headers={
            'Authorization': 'Bearer ' + token, 'Content-Type': content_type})
        with urllib.request.build_opener(NoRedirect()).open(req, timeout=90) as response:
            return response.read().decode().strip()

    deployment = post('upload?publishingType=USER_MANAGED', payload, 'multipart/form-data; boundary=' + boundary)
    check(re.fullmatch('[0-9a-fA-F-]{36}', deployment), 'Unexpected deployment ID')
    print('Central deployment', deployment, flush=True)
    for _ in range(40):
        state = json.loads(post('status?id=' + deployment))['deploymentState']
        if state == 'VALIDATED':
            print('Ready for manual publication in Central Portal')
            return
        check(state in ('PENDING', 'VALIDATING'), 'Inspect this deployment in Central Portal')
        time.sleep(10)
    raise SystemExit('Validation pending. Check the existing deployment before retrying.')


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('archive', type=Path)
    parser.add_argument('version')
    parser.add_argument('digest')
    parser.add_argument('--repository', type=Path, required=True)
    parser.add_argument('--stage', action='store_true')
    args = parser.parse_args()
    if args.stage:
        check(datetime.now(timezone.utc).year >= 2027, 'Staging opens in January 2027')
        user, secret = os.environ.pop('CENTRAL_USERNAME'), os.environ.pop('CENTRAL_PASSWORD')
        check(user and secret, 'Missing Central token')
        stage(bundle(args), user, secret)
    else:
        bundle(args)
        print('Rehearsal complete. Temporary signatures discarded. No upload.')
