#!/usr/bin/env python3
"""Survival reachability check: which Oritech items/blocks can be made from mined resources with the
recipes and machines this port actually implements. Run after tools/convert.py.
Usage: python3 tools/reach.py [item ...]   (no args: list everything unreachable)"""
import glob, json, os, sys

A = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'src/main/resources/assets/oritech')
# machine recipe type -> blocks that must exist to run it (machines this port implements)
MACHINE = {
    'pulverizer': ['oritech:pulverizer_block'], 'grinder': ['oritech:fragment_forge_block'],
    'assembler': ['oritech:assembler_block'], 'foundry': ['oritech:foundry_block'], 'centrifuge': ['oritech:centrifuge_block'],
    'centrifuge_fluid': ['oritech:centrifuge_block', 'oritech:machine_fluid_addon'], 'refinery': ['oritech:refinery_block'],
    'cooler': ['oritech:cooler_block'], 'atomic_forge': ['oritech:atomic_forge_block', 'oritech:laser_arm_block'],
    'deep_drill': ['oritech:deep_drill_block', 'oritech:laser_arm_block'], 'laser': ['oritech:laser_arm_block'], 'particle_collision': ['oritech:accelerator_controller', 'oritech:accelerator_ring', 'oritech:accelerator_motor'],
}
MULTI = {'atomic_forge', 'deep_drill', 'laser', 'assembler', 'foundry', 'centrifuge', 'centrifuge_fluid', 'grinder', 'refinery', 'cooler'}
MINED = {'oritech:raw_nickel', 'oritech:raw_platinum', 'oritech:raw_uranium', 'oritech:copper_ore', 'oritech:nickel_ore',
         'fluid:water', 'fluid:lava', 'fluid:oil'} | {'oritech:resource_node_' + n for n in ['coal', 'copper', 'diamond', 'emerald', 'gold', 'iron', 'lapis', 'nickel', 'platinum', 'redstone', 'uranium']}

ore = {k: {m[0] for m in v} for k, v in json.load(open(f'{A}/legacy/oredict.json')).items()}
have = set(MINED)
assumed = set()


def ok(i):
    """1.12 ingredient json (crafting or machine) satisfied?"""
    if isinstance(i, list):
        return any(ok(x) for x in i)
    if 'any' in i:
        return any(ok(x) for x in i['any'])
    if i.get('type') == 'minecraft:item_nbt':
        return 'fluid:' + i['nbt'].split('"')[1] in have
    if 'ore' in i:
        if i['ore'] in ore:
            return any(m in have or not m.startswith('oritech:') for m in ore[i['ore']])
        assumed.add(i['ore'])
        return True
    it = i['item']
    return not it.startswith('oritech:') or it in have


rules = []  # (needs list-of-ingredients, extra required ids, produced ids, name)
for f in glob.glob(f'{A}/recipes/*.json'):
    j = json.load(open(f))
    ings = list(j['key'].values()) if 'key' in j else j['ingredients']
    rules.append((ings, [], [j['result']['item']], os.path.basename(f)))
for s in json.load(open(f'{A}/legacy/smelting.json')):
    rules.append(([s['input']], [], [s['output']['item']], 'smelt'))
rules.append(([{'item': 'oritech:copper_ore'}], [], ['oritech:copper_ingot'], 'smelt'))
for t, need in MACHINE.items():
    p = f'{A}/machine_recipes/{t}.json'
    if not os.path.exists(p):
        continue
    for r in json.load(open(p)):
        extra = list(need) + (['oritech:machine_core_1'] if t in MULTI else [])
        ins = list(r['inputs'])
        if r.get('fluidInput'):
            extra.append('fluid:' + r['fluidInput']['fluid'])
        outs = [o['item'] for o in r['outputs']] + ['fluid:' + o['fluid'] for o in r.get('fluidOutputs') or []]
        rules.append((ins, extra, outs, r['name']))

how = {}
changed = True
while changed:
    changed = False
    for ings, extra, outs, name in rules:
        if all(o in have for o in outs):
            continue
        if all(ok(i) for i in ings) and all(e in have for e in extra):
            for o in outs:
                if o not in have:
                    have.add(o)
                    how[o] = name
                    changed = True

allids = {'oritech:' + n for n in json.load(open(f'{A}/legacy/items.json')) + json.load(open(f'{A}/legacy/blocks.json'))}
allids |= {o for _, _, outs, _ in rules for o in outs if o.startswith('oritech:')}
if len(sys.argv) > 1:
    for q in sys.argv[1:]:
        q = q if ':' in q else 'oritech:' + q
        print(q, 'YES via ' + how.get(q, 'mined') if q in have else 'NO')
        if os.environ.get('TRACE') and q in how:  # first rule that made each oritech thing this one needs
            seen, todo = set(), [q]
            while todo:
                x = todo.pop()
                if x in seen or x not in how:
                    continue
                seen.add(x)
                r = next(r for r in rules if how[x] == r[3])
                deps = [e for e in r[1]] + [d for i in r[0] for d in json.dumps(i).split('"') if d.startswith(('oritech:', 'fluid:'))]
                print('   ', x.split(':')[1], '<=', r[3], sorted(set(d.split(':')[1] for d in deps)))
                todo += deps
else:
    print('unreachable:', ' '.join(sorted(i.split(':')[1] for i in allids - have)))
    print('fluids:', sorted(h for h in have if h.startswith('fluid:')))
    print('assumed vanilla ores:', ' '.join(sorted(assumed)))
