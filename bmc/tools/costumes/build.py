"""Builds the costumes: python3 bmc/tools/costumes/build.py [preview dir]

The designs are savior.py and ava.py, drawn from the reference sheets in ref/; compare.py renders a costume beside its
sheet.

Writes each costume's skin and 3D pieces into the mod's resources, plain skins and capes into out/, and, given a
directory, preview renders of each costume there."""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import ava  # noqa: E402
import savior  # noqa: E402
import voxel  # noqa: E402

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '..', '..', 'src', 'main', 'resources')
OUT = os.path.join(HERE, 'out')

if __name__ == '__main__':
    previews = sys.argv[1] if len(sys.argv) > 1 else None
    os.makedirs(OUT, exist_ok=True)
    for costume, plain in ((savior.build(), 'Savior'), (savior.build(True), 'Savior_Hooded'), (ava.build(), 'Ava')):
        voxel.export(costume, RES, os.path.join(previews, costume.name + '.png') if previews else None)
        voxel.plain_skin(costume).save(os.path.join(OUT, plain + '_skin_slim.png'))
        if costume.name != 'savior_hooded':
            voxel.plain_cape(costume).save(os.path.join(OUT, plain + '_cape.png'))
        voxels, faces = costume.count()
        print(f'{costume.name}: {voxels} voxels, {faces} faces')
