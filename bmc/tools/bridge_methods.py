"""Rewrite 26.3-style overrides whose shape changed in 1.21.1, keeping their bodies as they are."""
import re, pathlib

USE = re.compile(r'(@Override\s*\n(\s*))public InteractionResult use\((\w+(?:\.\w+)*) (\w+), (\w+(?:\.\w+)*) (\w+), (\w+(?:\.\w+)*) (\w+)\) \{')
USE_ON = re.compile(r'(@Override\s*\n(\s*))(protected|public) InteractionResult useItemOn\(([^)]*)\) \{')
HOVER = re.compile(r'public void appendHoverText\((\w+(?:\.\w+)*) (\w+), (\w+(?:\.\w+)*) (\w+), (?:\w+(?:\.\w+)*\.)?TooltipDisplay (\w+), (?:java\.util\.function\.)?Consumer<(?:net\.minecraft\.network\.chat\.)?Component> (\w+), (\w+(?:\.\w+)*) (\w+)\) \{')

for f in pathlib.Path('src').rglob('*.java'):
    s = f.read_text(); t = s
    def use(m):
        ind = m.group(2)
        lt, l, pt, p, ht, h = m.group(3, 4, 5, 6, 7, 8)
        return (f'@Override\n{ind}public net.minecraft.world.InteractionResultHolder<net.minecraft.world.item.ItemStack> use({lt} {l}, {pt} {p}, {ht} {h}) {{\n'
                f'{ind}\treturn com.omnispell.compat.Interactions.held(use26({l}, {p}, {h}), {p}.getItemInHand({h}));\n{ind}}}\n\n'
                f'{ind}public InteractionResult use26({lt} {l}, {pt} {p}, {ht} {h}) {{')
    t = USE.sub(use, t)
    def use_on(m):
        ind, vis, params = m.group(2), m.group(3), m.group(4)
        names = [x.strip().split()[-1] for x in params.split(',')]
        return (f'@Override\n{ind}{vis} net.minecraft.world.ItemInteractionResult useItemOn({params}) {{\n'
                f'{ind}\treturn com.omnispell.compat.Interactions.onBlock(useItemOn26({", ".join(names)}));\n{ind}}}\n\n'
                f'{ind}{vis} InteractionResult useItemOn26({params}) {{')
    t = USE_ON.sub(use_on, t)
    t = t.replace('InteractionResult.TRY_WITH_EMPTY_HAND', 'InteractionResult.SUCCESS_NO_ITEM_USED')
    def hover(m):
        st, s_, ct, c, d, lines, ft, fl = m.groups()
        return (f'public void appendHoverText({st} {s_}, {ct} {c}, java.util.List<net.minecraft.network.chat.Component> {lines}$list, {ft} {fl}) {{\n'
                f'\t\tjava.util.function.Consumer<net.minecraft.network.chat.Component> {lines} = {lines}$list::add;')
    t = HOVER.sub(hover, t)
    if t != s:
        f.write_text(t); print(f)
