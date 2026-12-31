"""Makes DMSans_600.ttf from the 400 and 700 cuts of DM Sans 4.004, which come from the same variable font.
Riva ships 400 and 600. The 700 it started from is app/src/main/assets/DMSans_700Bold.ttf at the tag v3.1.0.

pip install fonttools
python tools/make_font.py <DMSans_400Regular.ttf> <DMSans_700Bold.ttf> <DMSans_600.ttf>
"""
import sys
from fontTools.designspaceLib import DesignSpaceDocument, AxisDescriptor, SourceDescriptor
from fontTools.ttLib import TTFont
from fontTools import varLib
from fontTools.varLib.instancer import instantiateVariableFont
A, B, out = sys.argv[1:4]
d = DesignSpaceDocument(); a = AxisDescriptor()
a.tag, a.name, a.minimum, a.default, a.maximum = 'wght', 'Weight', 400, 400, 700
d.addAxis(a)
for path, w in ((A, 400), (B, 700)):
    s = SourceDescriptor(); s.path = path; s.font = TTFont(path); s.location = {'Weight': w}; d.addSource(s)
vf, _, _ = varLib.build(d)
f = instantiateVariableFont(vf, {'wght': 600}, inplace=False)
# The instancer drops names and design axes it believes unused: take them again from the regular cut.
src = TTFont(A)
f['name'], f['STAT'] = src['name'], src['STAT']
n = f['name']
fam, sub, ps = 'DM Sans', 'SemiBold', 'DMSans-SemiBold'
n.names = [r for r in n.names if r.nameID not in (1, 2, 3, 4, 5, 6, 16, 17)]
for i, s in {1: fam + ' ' + sub, 2: 'Regular', 3: '4.004;GOOG;' + ps, 4: fam + ' ' + sub, 5: 'Version 4.004; 600 interpolated for Riva from the 400 and 700 cuts', 6: ps, 16: fam, 17: sub}.items():
    n.setName(s, i, 3, 1, 0x409)
f['OS/2'].usWeightClass = 600
f['head'].macStyle = 0
f['OS/2'].fsSelection = f['OS/2'].fsSelection & ~0b100001 | 0b1000000
st = f['STAT'].table
tags = [x.AxisTag for x in st.DesignAxisRecord.Axis]
for v in st.AxisValueArray.AxisValue if st.AxisValueArray else []:
    if v.Format in (1, 3) and tags[v.AxisIndex] == 'wght':
        v.Value = 600; v.ValueNameID = 271
        v.Flags &= ~2
        if v.Format == 3: v.Format = 1; del v.LinkedValue
f.save(out)
