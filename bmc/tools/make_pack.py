#!/usr/bin/env python3
"""Builds the Omnispell x Better MC pack: Better MC [FABRIC] BMC3 with Omnispell and the mods it builds on added,
as one Modrinth pack file (.mrpack) for the Modrinth app, Prism Launcher and similar.

Better MC's own file list, configs and extra files are taken as they are from its published pack; the added mods
only point at their own downloads on Modrinth. The Omnispell jar (bmc/build/libs) goes in the pack's overrides.

  python3 bmc/tools/make_pack.py             write bmc/pack/omnispell-bettermc.mrpack
  python3 bmc/tools/make_pack.py --download  also download every added jar to bmc/pack/mods (for testing)
"""
import hashlib, io, json, os, re, sys, time, urllib.parse, urllib.request, zipfile

GAME, LOADER = '1.21.1', 'fabric'
# Naturalist (and others) need a newer Fabric Loader and Fabric API than Better MC ships; both stay compatible with
# Better MC's own mods. Keep these in step with bmc/gradle.properties.
LOADER_VERSION = '0.19.5'
FABRIC_API = 'fabric-api'
# Better MC mods left out of the combined pack (file name prefixes).
# The update checker lays its button over Singleplayer and offers plain Better MC, which would replace this pack.
# Just Zoom sits on C, the third spell's key, and Omnispell makes shared keys all fire.
DROP = ('modpack-update-checker-', 'justzoom_')
BMC_URL = 'https://cdn.modrinth.com/data/NHUidpfR/versions/OdTbhRit/Better%20MC%20%5BFABRIC%5D%20BMC3%20v30.mrpack'
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.join(HERE, '..')
PACK = os.path.join(ROOT, 'pack')
API = 'https://api.modrinth.com/v2/'
UA = {'User-Agent': 'modpack-builder/1.0'}


def fetch(url, timeout=60):
    for attempt in range(4):
        try:
            return urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=timeout).read()
        except Exception as e:
            err = e
            time.sleep(2 + attempt * 2)
    raise err


def get(path):
    return json.loads(fetch(API + path))


def best_version(project):
    q = urllib.parse.urlencode({'loaders': json.dumps([LOADER]), 'game_versions': json.dumps([GAME])})
    versions = get(f'project/{urllib.parse.quote(project)}/version?{q}')
    if not versions:
        return None
    rank = {'release': 0, 'beta': 1, 'alpha': 2}
    best = min(rank.get(v['version_type'], 3) for v in versions)
    return max((v for v in versions if rank.get(v['version_type'], 3) == best), key=lambda v: v['date_published'])


def main():
    cache = os.path.join(PACK, 'bmc3.mrpack')
    if not os.path.exists(cache):
        os.makedirs(PACK, exist_ok=True)
        open(cache, 'wb').write(fetch(BMC_URL, 300))
    base = zipfile.ZipFile(cache)
    index = json.loads(base.read('modrinth.index.json'))
    # Better MC's mods by Modrinth project id, read from their download links.
    in_bmc = set()
    for f in index['files']:
        m = re.match(r'https://cdn\.modrinth\.com/data/([A-Za-z0-9]+)/', f['downloads'][0])
        if m:
            in_bmc.add(m.group(1))

    wanted = [l.split('#')[0].strip() for l in open(os.path.join(PACK, 'mods.txt'))]
    queue, seen, added, missing, report = [w for w in wanted if w], set(), [], [], []
    while queue:
        slug = queue.pop(0)
        if slug in seen:
            continue
        seen.add(slug)
        project = get('project/' + urllib.parse.quote(slug))
        seen.add(project['id'])
        if project['id'] in in_bmc:
            report.append(f"{project['title']} | (Better MC's own)")
            continue
        version = best_version(project['id'])
        if version is None:
            missing.append(f"{project['title']} (no {LOADER} {GAME} version)")
            continue
        in_bmc.add(project['id'])
        f = next((x for x in version['files'] if x['primary']), version['files'][0])
        added.append({'path': 'mods/' + f['filename'], 'hashes': {'sha1': f['hashes']['sha1'], 'sha512': f['hashes']['sha512']},
                      'env': {'client': 'required', 'server': 'required'}, 'downloads': [f['url']], 'fileSize': f['size']})
        report.append(f"{project['title']} | {version['version_number']} | {project['license']['id']} | {project['slug']}")
        for dep in version['dependencies']:
            if dep['dependency_type'] == 'required' and dep.get('project_id') and dep['project_id'] not in seen:
                queue.append(dep['project_id'])
        time.sleep(0.15)

    # Raise Fabric Loader and swap Better MC's Fabric API for the newest one for this Minecraft version.
    index['dependencies']['fabric-loader'] = LOADER_VERSION
    api = best_version(FABRIC_API)
    f = next((x for x in api['files'] if x['primary']), api['files'][0])
    index['files'] = [x for x in index['files'] if not os.path.basename(x['path']).startswith(('fabric-api-',) + DROP)]
    if DROP:
        report.append('Left out of Better MC: ' + ', '.join(d.rstrip('-') for d in DROP))
    added.append({'path': 'mods/' + f['filename'], 'hashes': {'sha1': f['hashes']['sha1'], 'sha512': f['hashes']['sha512']},
                  'env': {'client': 'required', 'server': 'required'}, 'downloads': [f['url']], 'fileSize': f['size']})
    report.append(f"Fabric API | {api['version_number']} (replaces Better MC's) | Fabric Loader {LOADER_VERSION}")
    index['files'] += added
    index['name'] = 'Omnispell x Better MC'
    index['versionId'] = 'bmc3-v30-omnispell'
    index['summary'] = 'Better MC [FABRIC] BMC3 v30 with Omnispell, Soul Bind and the mods Omnispell builds on.'
    out = os.path.join(PACK, 'omnispell-bettermc.mrpack')
    libs = os.path.join(ROOT, 'build', 'libs')
    jars = sorted(j for j in os.listdir(libs) if re.fullmatch(r'omnispell-[0-9][^/]*\.jar', j) and 'sources' not in j) if os.path.isdir(libs) else []
    with zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED) as z:
        z.writestr('modrinth.index.json', json.dumps(index, indent=2))
        # Files in bmc/pack/overrides replace Better MC's own (configs that have to differ for Omnispell's mods).
        ours = os.path.join(PACK, 'overrides')
        replaced = set()
        for folder, _, files in os.walk(ours):
            for f in files:
                path = os.path.join(folder, f)
                name = 'overrides/' + os.path.relpath(path, ours).replace(os.sep, '/')
                z.write(path, name)
                replaced.add(name)
        for name in base.namelist():
            if name != 'modrinth.index.json' and name not in replaced:
                z.writestr(base.getinfo(name), base.read(name))
        if jars:
            z.write(os.path.join(libs, jars[-1]), 'overrides/mods/' + jars[-1])
    with open(os.path.join(PACK, 'mods-resolved.txt'), 'w') as f:
        f.write('Added to Better MC BMC3 v30:\n' + '\n'.join(report) + '\n')
        if missing:
            f.write('\nNOT INCLUDED:\n' + '\n'.join(missing) + '\n')
    print(f"{len(index['files'])} mods ({len(added)} added) in {out}; Omnispell jar: {jars[-1] if jars else 'NOT FOUND'}")
    for m in missing:
        print('  missing:', m)

    if '--download' in sys.argv:
        mods = os.path.join(PACK, 'mods')
        os.makedirs(mods, exist_ok=True)
        for entry in added:
            target = os.path.join(mods, os.path.basename(entry['path']))
            if os.path.exists(target) and hashlib.sha1(open(target, 'rb').read()).hexdigest() == entry['hashes']['sha1']:
                continue
            data = fetch(entry['downloads'][0], 180)
            assert hashlib.sha1(data).hexdigest() == entry['hashes']['sha1'], target
            open(target, 'wb').write(data)
        print('downloaded to', mods)


if __name__ == '__main__':
    main()
