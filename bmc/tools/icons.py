"""The book's and the spell bar's small icons: 9x9, in greys, tinted when drawn. Run: python3 tools/icons.py [preview.png]"""
import os, sys
from PIL import Image

SHADE = {'#': 255, 'o': 195, '.': 130}
ICONS = {
    'attack': """
-------##
------#o#
-----#o#-
----#o#--
.--#o#---
-.#o#----
--.#-----
-o-..----
o--------""",
    'defense': """
-#######-
-#oo#oo#-
-#oo#oo#-
-#######-
-#oo#oo#-
-#oo#oo#-
--#o#o#--
---###---
----#----""",
    'conjuration': """
--##-##--
--##-##--
---------
##-###-##
##o###o##
--#####--
-#######-
-#######-
--##o##--""",
    'exploration': """
--#####--
-#--o--#-
#----##-#
#---##o-#
#o-#o#-o#
#-.oo---#
#-..----#
-#--o--#-
--#####--""",
    'ritual': """
----#----
---##----
---#o#---
---##o---
----#----
---ooo---
---###---
---###---
-#######-""",
    'base': """
---#-----
---##----
--##---#-
-###--##-
-##o#-##-
##oo###o#
##o-oo#o#
-#o--oo#-
--##o##--""",
    'command': """
---------
-----#---
-----##--
########-
#########
########-
-----##--
-----#---
---------""",
    'intention': """
---------
---###---
-##ooo##-
#oo###oo#
#o##-##o#
#oo###oo#
-##ooo##-
---###---
---------""",
    'charge': """
----###--
---###---
--###----
-######--
---###---
--###----
--##-----
-##------
-#-------""",
    'source': """
----#----
----#----
---###---
--#####--
--#o###--
-#o#####-
-#o#####-
--#o###--
---###---""",
    'attribute': """
------##-
----####-
---##o##-
--##o##--
-##o###--
-#o###---
-o###----
o--------
#--------""",
}
ORDER = list(ICONS)

def sheet():
    im = Image.new('RGBA', (128, 16), (0, 0, 0, 0))
    for i, name in enumerate(ORDER):
        rows = ICONS[name].strip('\n').split('\n')
        assert len(rows) == 9 and all(len(r) == 9 for r in rows), (name, [len(r) for r in rows])
        for y, r in enumerate(rows):
            for x, c in enumerate(r):
                if c != '-': im.putpixel((i * 10 + x, y), (SHADE[c],) * 3 + (255,))
    return im

if __name__ == '__main__':
    out = os.path.join(os.path.dirname(__file__), '../src/main/resources/assets/omnispell/textures/gui/icons.png')
    im = sheet(); im.save(out)
    if len(sys.argv) > 1:
        bg = Image.new('RGBA', im.size, (60, 70, 110, 255)); bg.alpha_composite(im)
        bg.crop((0, 0, 112, 10)).resize((1344, 120), Image.NEAREST).save(sys.argv[1])
