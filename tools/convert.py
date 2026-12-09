#!/usr/bin/env python3
"""Oritech 1.21 (branch 1.21 @ ffbbdde0c) -> Oritech Legacy 1.12.2 asset/data converter.

Writes into src/main/resources/assets/oritech:
  geo/ animations/ textures/ sounds/ sounds.json models/   copied (texture refs fixed for 1.12)
  blockstates/        copied ("" -> "normal", x:-90 -> 270) + generated for our special blocks
  lang/*.lang         from lang/*.json (block.oritech.x -> tile.oritech.x.name ...)
  legacy/items.json   plain items to register, legacy/blocks.json plain cube blocks
  legacy/oredict.json orename -> [[item, meta], ...]
  machine_recipes/<type>.json  Oritech machine recipes with 1.12 ingredients
  recipes/*.json      crafting (forge:ore_shaped / ore_shapeless)
  legacy/smelting.json
Run: python3 tools/convert.py   (log -> tools/convert.log)
"""
import json, os, glob, re, shutil, collections

HOME = os.path.expanduser('~')
REPO = f'{HOME}/mc-mods/_downloads/oritech-src/repo'
COMMON = f'{REPO}/common/src/main'
SRC_RES = f'{COMMON}/resources/assets/oritech'
SRC_GEN = f'{COMMON}/generated/assets/oritech'
TAGS = f'{COMMON}/generated/data'
RECIPES = f'{REPO}/neoforge/src/main/generated/data/oritech/recipe'
PROJ = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = f'{PROJ}/src/main/resources/assets/oritech'
LOG = []

def log(*a):
    LOG.append(' '.join(str(x) for x in a))

# ---------------------------------------------------------------- what we register
TOOLS_SKIP = {'weed_killer', 'wither_crop_block', 'wrench'}
EXTRA_ITEMS = ['copper_ingot']  # 1.12 has no vanilla copper
SPECIAL_ITEMS = ['target_designator', 'chainsaw', 'hand_drill', 'exo_boots', 'exo_chestplate', 'exo_helmet', 'exo_jetpack', 'exo_leggings', 'jetpack', 'jetpack_elytra', 'jetpack_exo_elytra']  # own Item classes, registered in Java
MACHINES = ['pulverizer_block', 'powered_furnace_block', 'assembler_block', 'foundry_block', 'centrifuge_block', 'fragment_forge_block',
            'basic_generator_block', 'bio_generator_block', 'lava_generator_block',
            'refinery_block', 'refinery_module_block', 'fuel_generator_block', 'cooler_block', 'steam_engine_block',
            'big_solar_panel_block', 'pump_block', 'laser_arm_block', 'deep_drill_block', 'atomic_forge_block', 'treefeller_block',
            'enchanter_block', 'enchantment_catalyst_block', 'drone_port_block', 'shrinker_block', 'augment_application_block']
# Oritech resource nodes (bedrock-hard, mined only by the deep drill)
NODES = ['resource_node_' + n for n in ['coal', 'copper', 'diamond', 'emerald', 'gold', 'iron', 'lapis', 'nickel', 'platinum', 'redstone', 'uranium']]
# machines drawn with a plain JSON block model (TileMachine, BlockMachine with def.geo = false): model when assembled / packaged
JSON_MACHINES = {'charger_block': ('charger_block', 'charger_block'), 'large_storage_block': ('large_storage_block', 'large_storage_block_packaged'),
                 'destroyer_block': ('destroyer_block', 'large_storage_block_packaged'), 'placer_block': ('placer_block', 'placer_block'), 'fertilizer_block': ('fertilizer_block', 'fertilizer_block'),
                 'power_pole_block': ('power_pole_block', 'large_storage_block_packaged'),
                 'simple_augment_station': ('simple_augment_station', 'large_storage_block_packaged'), 'advanced_augment_station': ('advanced_augment_station', 'large_storage_block_packaged'),
                 'arcane_augment_station': ('arcane_augment_station', 'large_storage_block_packaged')}
# MachineAddonBlock (face/facing/addon_used states come from Oritech's own blockstates); the extender has addon_used only
ADDONS = ['machine_speed_addon', 'machine_efficiency_addon', 'machine_ultimate_addon', 'machine_processing_addon',
          'machine_capacitor_addon', 'machine_acceptor_addon', 'machine_fluid_addon', 'machine_extender', 'capacitor_addon_extender', 'steam_boiler_addon',
          'quarry_addon', 'machine_yield_addon', 'machine_silk_touch_addon', 'machine_hunter_addon', 'crop_filter_addon', 'machine_combi_addon',
          'machine_redstone_addon', 'machine_inventory_proxy_addon']
# phase 4: own Block/Item classes registered in Java (recipes kept, not auto-registered as plain blocks/items)
PHASE4 = ['simple_augment_station', 'advanced_augment_station', 'arcane_augment_station', 'reactor_wall', 'reactor_vent', 'reactor_reflector', 'reactor_heat_pipe', 'reactor_condenser', 'reactor_fuel_port', 'reactor_absorber_port',
          'reactor_rod', 'reactor_double_rod', 'reactor_quad_rod', 'reactor_energy_port', 'reactor_redstone_port', 'reactor_controller', 'spawner_cage_block', 'spawner_controller_block', 'electric_mace', 'portable_laser', 'promethium_pickaxe', 'promethium_axe', 'machine_frame_block', 'block_destroyer_head', 'block_placer_head', 'block_fertilizer_head', 'frame_gantry_arm', 'quarry_beam_ring', 'industrial_glass_block', 'accelerator_controller', 'accelerator_ring', 'accelerator_motor', 'accelerator_sensor', 'particle_collector_block', 'black_hole_block',
          'item_pipe_duct_block', 'fluid_pipe_duct_block', 'energy_pipe_duct_block', 'superconductor_duct_block', 'ceiling_light', 'ceiling_light_hanging',
          'low_yield_nuke', 'nuke', 'creative_storage_block', 'creative_tank_block', 'black_hole_inner', 'black_hole_middle', 'black_hole_outer']
OTHER_SPECIAL = ['small_tank_block', 'metal_beam_block', 'pump_trunk_block'] + list(JSON_MACHINES) + PHASE4
# 1.21 fluid ids / c: fluid tags -> 1.12 Forge fluid names
FLUIDS = {'oil': 'oil', 'heavy_oil': 'heavy_oil', 'diesel': 'diesel', 'naphtha': 'naphtha', 'fuel': 'turbofuel', 'turbofuel': 'turbofuel',
          'high_power_biodiesel': 'turbofuel', 'biofuel': 'biofuel', 'biodiesel': 'biofuel', 'sulfuric_acid': 'sulfuric_acid',
          'mineral_slurry': 'mineral_slurry', 'silicon_wash': 'silicon_wash', 'sheol_fire': 'sheol_fire', 'strange_matter': 'strange_matter',
          'steam': 'steam', 'water': 'water', 'lava': 'lava'}
CORES = [f'machine_core_{i}' for i in range(1, 8)]
PIPES = {'item_pipe': 'item', 'fluid_pipe': 'fluid', 'energy_pipe': 'energy', 'superconductor': 'energy'}
SPECIAL_BLOCKS = set(MACHINES) | set(CORES) | set(PIPES) | {'small_storage_block'} | set(ADDONS) | set(OTHER_SPECIAL)
EXTRA_BLOCKS = ['copper_ore', 'copper_block']
BLOCK_SKIP = {'capacitor_addon_extender'}

# ---------------------------------------------------------------- 1.21 -> 1.12 vanilla ids
DYES = ['white', 'orange', 'magenta', 'light_blue', 'yellow', 'lime', 'pink', 'gray', 'light_gray', 'cyan', 'purple', 'blue', 'brown', 'green', 'red', 'black']
SAME = '''iron_ingot gold_ingot diamond redstone glowstone_dust gunpowder paper string clay_ball ender_pearl ender_eye blaze_powder blaze_rod
bone quartz emerald coal nether_star glass_bottle cauldron hopper dispenser dropper comparator repeater redstone_torch iron_bars tnt
elytra book wheat slime_ball rotten_flesh obsidian netherrack end_stone ice packed_ice gravel sand dirt clay snow brewing_stand
chest crafting_table furnace golden_carrot fire_charge prismarine_shard prismarine_crystals iron_nugget gold_nugget iron_sword iron_axe
diamond_pickaxe glowstone redstone_block observer saddle enchanting_table feather leather bowl stick glass cobblestone stone
lapis_block iron_block gold_block diamond_block emerald_block coal_block quartz_block piston sticky_piston lever stone_button
blaze_powder magma_cream ghast_tear spider_eye fermented_spider_eye apple carrot potato beetroot melon pumpkin cactus vine
waterlily red_mushroom brown_mushroom nether_wart reeds sapling tallgrass deadbush water_bucket lava_bucket bucket milk_bucket
chorus_fruit_popped shulker_shell nether_brick sugar egg flint'''.split()
VAN = {n: ('minecraft:' + n, 0) for n in SAME}
VAN.update({
    'heavy_core': ('minecraft:anvil', 0),  # 1.12 has no heavy core (trial chambers): electric mace uses an anvil
    'respawn_anchor': ('minecraft:end_crystal', 0),  # spawner controller uses an end crystal
    # 1.12 stand-ins for 1.21-only items in augment research costs
    'heart_of_the_sea': ('minecraft:prismarine_crystals', 0), 'lodestone': ('minecraft:compass', 0), 'phantom_membrane': ('minecraft:feather', 0),
    'spyglass': ('minecraft:ender_eye', 0), 'wind_charge': ('minecraft:fire_charge', 0),
    'sculk_sensor': ('minecraft:observer', 0),
    'glowstone': ('minecraft:glowstone', 0), 'lapis_lazuli': ('minecraft:dye', 4), 'charcoal': ('minecraft:coal', 1),
    'bone_meal': ('minecraft:dye', 15), 'ink_sac': ('minecraft:dye', 0), 'cocoa_beans': ('minecraft:dye', 3),
    'popped_chorus_fruit': ('minecraft:chorus_fruit_popped', 0), 'lily_pad': ('minecraft:waterlily', 0),
    'sugar_cane': ('minecraft:reeds', 0), 'short_grass': ('minecraft:tallgrass', 1), 'tall_grass': ('minecraft:double_plant', 2),
    'fern': ('minecraft:tallgrass', 2), 'large_fern': ('minecraft:double_plant', 3), 'nether_quartz_ore': ('minecraft:quartz_ore', 0),
    'red_sand': ('minecraft:sand', 1), 'wool': ('minecraft:wool', 0), 'white_wool': ('minecraft:wool', 0), 'snow_block': ('minecraft:snow', 0),
    'brown_mushroom_block': ('minecraft:brown_mushroom_block', 0), 'red_mushroom_block': ('minecraft:red_mushroom_block', 0),
    'nether_wart_block': ('minecraft:nether_wart_block', 0), 'wither_skeleton_skull': ('minecraft:skull', 1),
    'iron_ore': ('minecraft:iron_ore', 0), 'gold_ore': ('minecraft:gold_ore', 0), 'coal_ore': ('minecraft:coal_ore', 0),
    'oak_planks': ('minecraft:planks', 0), 'oak_log': ('minecraft:log', 0), 'melon_slice': ('minecraft:melon', 0),
    'copper_ingot': ('oritech:copper_ingot', 0), 'kelp': None, 'dried_kelp': None,
    'netherite_ingot': None, 'netherite_scrap': None, 'amethyst_block': None, 'amethyst_cluster': None,
    'budding_amethyst': None, 'echo_shard': None, 'sculk': None, 'deepslate': None, 'reinforced_deepslate': None,
    'crafter': ('minecraft:crafting_table', 0), 'blast_furnace': ('minecraft:furnace', 0), 
    'honeycomb': None, 'shroomlight': ('minecraft:glowstone', 0),
    'dripstone_block': None, 'pointed_dripstone': None, 'ancient_debris': None, 'raw_iron': None, 'raw_gold': None, 'raw_copper': None,
    'wither_rose': ('minecraft:red_flower', 0),
})
for i, d in enumerate(DYES):
    VAN[d + '_dye'] = ('minecraft:dye', 15 - i)
VAN['blue_dye'] = ('minecraft:dye', 4)

# tag -> 1.12 orename (overrides; the rest are derived from c:<kind>/<material>)
TAG_ORE = {
    'c:ender_pearls': 'enderpearl', 'c:glass_blocks': 'blockGlass', 'c:obsidians': 'obsidian', 'c:obsidians/normal': 'obsidian',
    'c:leathers': 'leather', 'c:cobblestones': 'cobblestone', 'c:cobblestones/normal': 'cobblestone', 'c:chests': 'chest',
    'c:chests/wooden': 'chestWood', 'c:feathers': 'feather', 'c:sandstone/blocks': 'sandstone', 'c:sandstone/red_blocks': 'sandstone',
    'c:sands/colorless': 'sand', 'minecraft:planks': 'plankWood', 'minecraft:logs': 'logWood', 'c:gems/lapis': 'gemLapis',
    'c:gems/quartz': 'gemQuartz', 'c:silicon': 'itemSilicon', 'c:carbon_fibre': 'fiberCarbon', 'c:fuels/bio': 'fuelBio',
    'c:fuels/block/bio': 'blockFuelBio', 'c:mushrooms': 'listAllmushroom', 'c:chains': None, 'c:circuits/basic': 'circuitBasic',
    'c:circuits/advanced': 'circuitAdvanced', 'c:circuits/elite': 'circuitElite', 'c:foods/food_poisoning': None,
    'minecraft:flowers': None, 'minecraft:dirt': 'dirt', 'minecraft:sand': 'sand', 'minecraft:wool': 'wool', 'c:plates/plastic': 'platePlastic', 'c:plastics': 'itemPlastic',
}
TAG_ITEMS = {  # tags that are really a few items
    'minecraft:coals': [('minecraft:coal', 0), ('minecraft:coal', 1)],
    'c:player_workstations/furnaces': [('minecraft:furnace', 0)],
    'minecraft:soul_fire_base_blocks': [('minecraft:soul_sand', 0)],
    'minecraft:iron_ores': [('minecraft:iron_ore', 0)], 'minecraft:gold_ores': [('minecraft:gold_ore', 0)],
    'minecraft:coal_ores': [('minecraft:coal_ore', 0)], 'minecraft:diamond_ores': [('minecraft:diamond_ore', 0)],
    'minecraft:redstone_ores': [('minecraft:redstone_ore', 0)], 'minecraft:lapis_ores': [('minecraft:lapis_ore', 0)],
    'minecraft:copper_ores': [('oritech:copper_ore', 0)],
}
KIND = {'ingots': 'ingot', 'dusts': 'dust', 'nuggets': 'nugget', 'gems': 'gem', 'ores': 'ore', 'storage_blocks': 'block',
        'plates': 'plate', 'clumps': 'clump', 'raw_materials': 'raw', 'crops': 'crop', 'seeds': 'seed'}

def camel(s):
    return ''.join(p.capitalize() for p in s.split('_'))

def tag_ore(tag):
    if tag in TAG_ORE:
        return TAG_ORE[tag]
    ns, path = tag.split(':', 1)
    parts = path.split('/')
    if ns == 'c' and len(parts) == 2 and parts[0] in KIND:
        if parts[0] == 'raw_materials':
            return None  # no 1.12 convention; resolved to items
        return KIND[parts[0]] + camel(parts[1])
    return None

def load_tag(tag, seen=None):
    """1.21 item tag -> list of 1.21 ids (recursive, generated tags only)."""
    seen = seen or set()
    if tag in seen:
        return []
    seen.add(tag)
    ns, path = tag.split(':', 1)
    f = f'{TAGS}/{ns}/tags/item/{path}.json'
    if not os.path.exists(f):
        return []
    out = []
    for v in json.load(open(f))['values']:
        v = v if isinstance(v, str) else v['id']
        out += load_tag(v[1:], seen) if v.startswith('#') else [v]
    return out

OREDICT = collections.defaultdict(set)
OUR_ITEMS = set()

def item112(i):
    """1.21 item id -> (1.12 id, meta) or None"""
    ns, n = i.split(':', 1)
    if ns == 'oritech':
        return (i, 0) if n in OUR_ITEMS else None
    if ns == 'minecraft':
        return VAN.get(n)
    return None

def ingredient(x):
    """1.21 ingredient -> 1.12 ingredient dict ({ore}|{item,data}|{items:[...]}) or None"""
    if isinstance(x, list):
        alts = [ingredient(y) for y in x]
        alts = [a for a in alts if a]
        return alts[0] if len(alts) == 1 else ({'any': alts} if alts else None)
    if 'tag' in x:
        t = x['tag']
        if t in TAG_ITEMS:
            its = TAG_ITEMS[t]
            return {'item': its[0][0], 'data': its[0][1]} if len(its) == 1 else {'any': [{'item': a, 'data': m} for a, m in its]}
        ore = tag_ore(t)
        members = [m for m in (item112(i) for i in load_tag(t)) if m]
        if t.startswith('c:raw_materials/') and t.count('/') == 1:  # 1.12: the ore block is the raw material
            alts = [{'ore': 'ore' + camel(t.split('/')[1])}] + [{'item': a, 'data': m} for a, m in members]
            return alts[0] if len(alts) == 1 else {'any': alts}
        if ore:
            for m in members:
                OREDICT[ore].add(m)
            return {'ore': ore}
        if members:
            return members_ing(members)
        log('drop tag', t)
        return None
    b = re.fullmatch(r'oritech:still_([a-z_]+)_bucket', x['item'])
    if b and b.group(1) in FLUIDS:
        return {'bucket': FLUIDS[b.group(1)]}
    m = item112(x['item'])
    if not m:
        log('drop item', x['item'])
        return None
    return {'item': m[0], 'data': m[1]}

def members_ing(members):
    if len(members) == 1:
        return {'item': members[0][0], 'data': members[0][1]}
    return {'any': [{'item': a, 'data': m} for a, m in members]}

def result(r):
    m = item112(r['id'])
    if not m:
        log('drop result', r['id'])
        return None
    return {'item': m[0], 'data': m[1], 'count': r.get('count', 1)}

def fluid(f):
    if not f:
        return None
    n = f['fluid'] if isinstance(f, dict) else f
    n = n.lstrip('#').split(':')[-1]
    if n.startswith('still_'):
        n = n[6:]
    if n not in FLUIDS:
        log('fluid unmapped', n)
    n = FLUIDS.get(n, n)
    return {'fluid': n, 'amount': f.get('amount', 1000) if isinstance(f, dict) else 1000}

# ---------------------------------------------------------------- assets
def fix_tex(s):
    return re.sub(r'^minecraft:(block|item)/', lambda m: 'minecraft:%ss/' % m.group(1), s) if isinstance(s, str) else s

def fix_model(j):
    if 'textures' in j:
        j['textures'] = {k: fix_tex(v) for k, v in j['textures'].items()}
    j.pop('render_type', None)
    j.pop('format_version', None)
    j.pop('loader', None)
    for el in j.get('elements', []):
        r = el.get('rotation')
        if r and r.get('angle') not in (0, 22.5, -22.5, 45, -45):
            log('model rotation clamp', r)
            el.pop('rotation')
    return j

def fix_variant(v):
    if isinstance(v, list):
        return [fix_variant(x) for x in v]
    v = dict(v)
    if 'model' in v:  # 1.12 vanilla blockstates resolve "ns:x" to models/block/x.json
        ns, path = v['model'].split(':', 1) if ':' in v['model'] else ('minecraft', v['model'])
        v['model'] = ns + ':' + (path[6:] if path.startswith('block/') else path)
    for k in ('x', 'y'):
        if k in v:
            v[k] = v[k] % 360
    return v

def sort_key(k):  # 1.12 looks variants up as 'a=x,b=y' with property names sorted
    return 'normal' if k == '' else ','.join(sorted(k.split(',')))

def fix_blockstate(j):
    if 'variants' in j:
        j['variants'] = {sort_key(k): fix_variant(v) for k, v in j['variants'].items()}
    if 'multipart' in j:
        for p in j['multipart']:
            p['apply'] = fix_variant(p['apply'])
    for k in list(j):
        if k not in ('variants', 'multipart'):
            j.pop(k)
    return j

def copy_assets():
    for sub in ['geo', 'animations', 'textures', 'sounds']:
        shutil.copytree(f'{SRC_RES}/{sub}', f'{OUT}/{sub}', dirs_exist_ok=True)
    shutil.copy(f'{SRC_RES}/sounds.json', f'{OUT}/sounds.json')
    shutil.copy(f'{SRC_RES}/icon.png', f'{PROJ}/src/main/resources/oritech_logo.png')
    for kind in ['models/block', 'models/item', 'blockstates']:
        os.makedirs(f'{OUT}/{kind}', exist_ok=True)
        for base in [SRC_GEN, SRC_RES]:  # resources override generated
            for f in glob.glob(f'{base}/{kind}/**/*.json', recursive=True):
                rel = os.path.relpath(f, f'{base}/{kind}')
                j = json.load(open(f))
                j = fix_blockstate(j) if kind == 'blockstates' else fix_model(j)
                dst = f'{OUT}/{kind}/{rel}'
                os.makedirs(os.path.dirname(dst), exist_ok=True)
                json.dump(j, open(dst, 'w'), indent=1)

def write_json(rel, j):
    if rel.startswith('blockstates/'):
        j = fix_blockstate(j)
    p = f'{OUT}/{rel}'
    os.makedirs(os.path.dirname(p), exist_ok=True)
    json.dump(j, open(p, 'w'), indent=1)

BLOCK_DISPLAY = {  # vanilla block/block display, for block models that do not inherit it
    'gui': {'rotation': [30, 225, 0], 'translation': [0, 0, 0], 'scale': [0.625] * 3},
    'ground': {'rotation': [0, 0, 0], 'translation': [0, 3, 0], 'scale': [0.25] * 3},
    'fixed': {'rotation': [0, 0, 0], 'translation': [0, 0, 0], 'scale': [0.5] * 3},
    'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [0.375] * 3},
    'firstperson_righthand': {'rotation': [0, 45, 0], 'translation': [0, 0, 0], 'scale': [0.4] * 3},
    'firstperson_lefthand': {'rotation': [0, 225, 0], 'translation': [0, 0, 0], 'scale': [0.4] * 3}}

def special_states():
    facing4 = {f'facing={f}': {'model': 'oritech:block/empty', 'y': r} for f, r in [('north', 0), ('east', 90), ('south', 180), ('west', 270)]}
    write_json('models/block/empty.json', {'textures': {'particle': 'oritech:block/machine_particle_texture'}, 'elements': []})
    for m in MACHINES:
        write_json(f'blockstates/{m}.json', {'variants': {f'assembled={a},{k}': v for k, v in facing4.items() for a in ('true', 'false')}})
    for m, (on, off) in JSON_MACHINES.items():
        src = [f'{b}/blockstates/{m}.json' for b in (SRC_RES, SRC_GEN) if os.path.exists(f'{b}/blockstates/{m}.json')]
        orig = json.load(open(src[0])).get('variants', {}) if src else {}
        if any('machine_assembled' in k and 'facing=' in k for k in orig):  # keep Oritech's own rotations (the power pole model is turned)
            write_json(f'blockstates/{m}.json', {'variants': {k.replace('machine_assembled', 'assembled'): v for k, v in orig.items()}})
            continue
        write_json(f'blockstates/{m}.json', {'variants': {f'assembled={a},facing={f}': {'model': f'oritech:block/{on if a == "true" else off}', 'y': r}
                   for f, r in [('north', 0), ('east', 90), ('south', 180), ('west', 270)] for a in ('true', 'false')}})
    # GeckoLib 3 cannot hold a finished animation's last frame (GeckoLib 4 thenPlayAndHold): add "<anim>ed" loops = last frame
    for m, anims in {'big_solar_panel_block': {'fold': 'folded'}}.items():
        f = f'{OUT}/animations/block/models/{m}.animation.json'
        j = json.load(open(f))
        for src, dst in anims.items():
            bones = {}
            for b, chans in j['animations'][src].get('bones', {}).items():
                bones[b] = {}
                for ch, kf in chans.items():
                    if isinstance(kf, dict) and kf and all(k.replace('.', '').isdigit() for k in kf):
                        last = kf[max(kf, key=float)]
                        bones[b][ch] = {'0.0': last if isinstance(last, dict) else {'vector': last}}
                    else:
                        bones[b][ch] = kf
            j['animations'][dst] = {'loop': True, 'animation_length': 0.5, 'bones': bones}
        json.dump(j, open(f, 'w'), indent=1)
    for c in CORES:
        write_json(f'blockstates/{c}.json', {'variants': {'used=false': {'model': f'oritech:block/{c}'}, 'used=true': {'model': 'oritech:block/empty'}}})
    dirs = {'north': {}, 'south': {'y': 180}, 'east': {'y': 90}, 'west': {'y': 270}, 'up': {'x': 270}, 'down': {'x': 90}}
    for p, kind in PIPES.items():
        conn = {'item': 'item_pipe_connection_outer', 'fluid': 'fluid_pipe_connection_outer', 'energy': 'generic_pipe_connection_outer'}[kind]
        mp = [{'when': {'straight': 'false'}, 'apply': {'model': f'oritech:block/{p}_inner'}}]
        for d, rot in dirs.items():
            mp.append({'when': {d: '1|2|3', 'straight': 'false'}, 'apply': dict(model=f'oritech:block/{p}_outer', **rot)})
            mp.append({'when': {d: '2'}, 'apply': dict(model=f'oritech:block/{conn}', **rot)})
            mp.append({'when': {d: '3'}, 'apply': dict(model='oritech:block/item_pipe_connection_outer_motor' if kind == 'item' else f'oritech:block/{conn}', **rot)})
        for d, rot in [('north', {}), ('east', {'y': 90}), ('down', {'x': 90})]:
            mp.append({'when': {d: '1', 'straight': 'true'}, 'apply': dict(model=f'oritech:block/{p}_straight', **rot)})
        write_json(f'blockstates/{p}.json', {'multipart': mp})
        write_json(f'models/item/{p}.json', {'parent': f'oritech:block/{p}_straight', 'display': {
            'gui': {'rotation': [30, 45, 0], 'scale': [0.9, 0.9, 0.9]}, 'ground': {'scale': [0.5, 0.5, 0.5]},
            'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [0.375, 0.375, 0.375]},
            'firstperson_righthand': {'rotation': [0, 45, 0], 'scale': [0.4, 0.4, 0.4]}}})
    tdir = {'target_dir=%s' % d: dict(model='oritech:block/small_storage_block', **r) for d, r in
            [('north', {}), ('south', {'y': 180}), ('east', {'y': 90}), ('west', {'y': 270}), ('up', {'x': 270}), ('down', {'x': 90})]}
    write_json('blockstates/small_storage_block.json', {'variants': tdir})
    write_json('blockstates/capacitor_addon_extender.json', {'variants': {f'addon_used={b}': {'model': 'oritech:capacitor_addon_extender'} for b in ('true', 'false')}})
    # small tank: Oritech draws the item with a BER; we use the block model
    write_json('models/item/small_tank_block.json', {'parent': 'oritech:block/small_tank_block', 'display': BLOCK_DISPLAY})
    # fluid blocks: Forge fluid model, one variant per fluid block
    json.dump({'forge_marker': 1, 'variants': {f: [{'model': 'forge:fluid', 'custom': {'fluid': f}}]
               for f in sorted(set(FLUIDS.values()) - {'water', 'lava'})}}, open(f'{OUT}/blockstates/fluids.json', 'w'), indent=1)
    # copper (1.12 has none): reuse Oritech's own art, tinted copper
    from PIL import Image
    def tint(src, dst):
        im = Image.open(src).convert('RGBA')
        px = im.load()
        for y in range(im.size[1]):
            for x in range(im.size[0]):
                r, g, b, a = px[x, y]
                l = (r + g + b) / 3 / 255
                px[x, y] = (min(255, int(l * 255 * 1.15 + 30)), int(l * 150 + 10), int(l * 95), a)
        im.save(dst)
    tint(f'{SRC_RES}/textures/item/nickel_ingot.png', f'{OUT}/textures/item/copper_ingot.png')
    tint(f'{SRC_RES}/textures/block/nickel_ore.png', f'{OUT}/textures/block/copper_ore.png')
    write_json('models/item/copper_ingot.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'oritech:item/copper_ingot'}})
    write_json('models/block/copper_ore.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': 'oritech:block/copper_ore'}})
    write_json('blockstates/copper_ore.json', {'variants': {'normal': {'model': 'oritech:block/copper_ore'}}})
    tint(f'{SRC_RES}/textures/block/nickel_block.png', f'{OUT}/textures/block/copper_block.png')
    write_json('models/block/copper_block.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': 'oritech:block/copper_block'}})
    write_json('blockstates/copper_block.json', {'variants': {'normal': {'model': 'oritech:block/copper_block'}}})
    write_json('models/item/copper_block.json', {'parent': 'oritech:block/copper_block'})
    write_json('recipes/legacy_copper_block.json', {'type': 'forge:ore_shaped', 'pattern': ['###', '###', '###'],
               'key': {'#': {'type': 'forge:ore_dict', 'ore': 'ingotCopper'}}, 'result': {'item': 'oritech:copper_block'}})
    write_json('recipes/legacy_copper_unblock.json', {'type': 'forge:ore_shapeless', 'ingredients': [{'type': 'forge:ore_dict', 'ore': 'blockCopper'}],
               'result': {'item': 'oritech:copper_ingot', 'count': 9}})

# ---------------------------------------------------------------- registry lists
def shrink_held():
    # GeckoLib 4 item renderer vs 1.12 builtin/entity: machines looked 2x too big in hand
    for f in glob.glob(f'{OUT}/models/item/*.json'):
        j = json.load(open(f))
        if j.get('parent') != 'builtin/entity':
            continue
        for k, d in j.get('display', {}).items():
            if 'person' in k and 'scale' in d:
                d['scale'] = [round(v * 0.5, 3) for v in d['scale']]
        json.dump(j, open(f, 'w'), indent=1)

def registries():
    items = []
    for f in sorted(glob.glob(f'{OUT}/models/item/*.json')):
        n = os.path.basename(f)[:-5]
        par = json.load(open(f)).get('parent', '')
        if par.endswith('item/generated') or par.endswith('item/handheld'):
            if n in TOOLS_SKIP or n.startswith('still_'):
                continue
            items.append(n)
    blocks = []
    for f in sorted(glob.glob(f'{OUT}/blockstates/*.json')):
        n = os.path.basename(f)[:-5]
        j = json.load(open(f))
        if n in SPECIAL_BLOCKS or n in BLOCK_SKIP or n.startswith(('resource_node', 'reactor_')) or list(j.get('variants', {})) != ['normal']:
            continue
        mf = f'{OUT}/models/block/{n}.json'
        if not os.path.exists(mf):
            continue
        par = json.load(open(mf)).get('parent', '')
        if par in ('minecraft:block/cube_all', 'block/cube_all', 'minecraft:block/cube_column', 'minecraft:block/cube_bottom_top', 'minecraft:block/cube'):
            if os.path.exists(f'{OUT}/models/item/{n}.json'):
                blocks.append(n)
    for n in EXTRA_ITEMS:
        if n not in items:
            items.append(n)
    blocks += [b for b in EXTRA_BLOCKS if b not in blocks]
    write_json('models/item/copper_ore.json', {'parent': 'oritech:block/copper_ore'})
    OUR_ITEMS.update(items, blocks, MACHINES, CORES, PIPES, ['small_storage_block'], ADDONS, OTHER_SPECIAL, NODES)
    items = [i for i in items if i not in SPECIAL_ITEMS]
    write_json('legacy/items.json', items)
    write_json('legacy/nodes.json', NODES)
    write_json('legacy/blocks.json', blocks)
    log('items', len(items), 'blocks', len(blocks))
    # oredict from c: tags for our own items
    for f in glob.glob(f'{TAGS}/c/tags/item/**/*.json', recursive=True):
        tag = 'c:' + os.path.relpath(f, f'{TAGS}/c/tags/item')[:-5]
        ore = tag_ore(tag)
        if ore:
            for i in load_tag(tag):
                m = item112(i)
                if m and m[0].startswith('oritech:'):
                    OREDICT[ore].add(m)
    OREDICT['ingotCopper'].add(('oritech:copper_ingot', 0))
    OREDICT['oreCopper'].add(('oritech:copper_ore', 0))
    OREDICT['blockCopper'].add(('oritech:copper_block', 0))

# ---------------------------------------------------------------- recipes
def recipes():
    machine = collections.defaultdict(list)
    smelt = []
    rdir = f'{OUT}/recipes'
    os.makedirs(rdir, exist_ok=True)
    for f in glob.glob(f'{rdir}/*.json'):
        if not os.path.basename(f).startswith('legacy_'):
            os.remove(f)
    for f in sorted(glob.glob(f'{RECIPES}/**/*.json', recursive=True)):
        rel = os.path.relpath(f, RECIPES)
        if rel.startswith('compat/'):
            continue
        j = json.load(open(f))
        t = j.get('type', '')
        name = rel[:-5].replace('/', '_')
        if t == 'oritech:augment_data':  # Oritech AugmentDataRecipe: keep everything, convert the cost ingredients
            def costs(lst):
                out = []
                for c in lst:
                    i = ingredient(c['ingredient'])
                    if i is None:
                        return None
                    out.append(dict(i, count=c.get('count', 1)))
                return out
            rc, ac = costs(j.get('researchCost', [])), costs(j.get('applyCost', []))
            if rc is None or ac is None:
                log('skip augment', name)
                continue
            machine['augment_data'].append({'name': rel[:-5].split('/')[-1], 'researchCost': rc, 'applyCost': ac, 'effect': j['effect'],
                                            'station': j['requiredStation'].split(':')[1], 'requirements': [r.split('/')[-1] for r in j['requirements']],
                                            'rf': j['rfCost'], 'time': j['time'], 'toggleable': j.get('toggleable', False), 'x': j.get('uiX', 0), 'y': j.get('uiY', 0)})
            continue
        if t.startswith('oritech:'):
            ins = [ingredient(x) for x in j.get('ingredients', [])]
            res = j.get('results', [])
            if t == 'oritech:deep_drill':  # 1.12 has no raw iron/gold/copper items: the drill gives the ore block
                RAW_ORE = {'minecraft:raw_iron': 'minecraft:iron_ore', 'minecraft:raw_gold': 'minecraft:gold_ore', 'minecraft:raw_copper': 'oritech:copper_ore'}
                res = [dict(r, id=RAW_ORE.get(r.get('id', r.get('item')), r.get('id', r.get('item')))) for r in res]
            outs = [result(r) for r in res]
            if any(i is None for i in ins) or (outs and outs[0] is None):
                log('skip', name)
                continue
            r = {'name': name, 'inputs': ins, 'outputs': [o for o in outs if o], 'time': j.get('time', 60)}
            for k in ('fluidInput', 'fluidOutput'):
                if j.get(k):
                    r[k] = fluid(j[k])
            if j.get('fluidOutputs'):
                r['fluidOutputs'] = [fluid(x) for x in j['fluidOutputs']]
            machine[t.split(':')[1]].append(r)
        elif t in ('minecraft:smelting',):
            i, o = ingredient(j['ingredient']), result(j['result'])
            if i and o:
                smelt.append({'input': i, 'output': o, 'xp': j.get('experience', 0)})
            else:
                log('skip smelt', name)
        elif t in ('minecraft:crafting_shaped', 'minecraft:crafting_shapeless'):
            o = result(j['result'])
            if not o:
                log('skip craft (result)', name)
                continue
            res = {'item': o['item'], 'data': o['data'], 'count': o['count']}
            if t.endswith('shaped'):
                key = {}
                bad = False
                for k, v in j['key'].items():
                    i = to_forge(ingredient(v))
                    if not i:
                        bad = True
                    key[k] = i
                if bad:
                    log('skip craft', name)
                    continue
                pat = j['pattern']
                w = max(len(r) for r in pat)
                pat = [r.ljust(w) for r in pat]
                out = {'type': 'forge:ore_shaped', 'pattern': pat, 'key': key, 'result': res}
            else:
                ings = [to_forge(ingredient(v)) for v in j['ingredients']]
                if not all(ings):
                    log('skip craft', name)
                    continue
                out = {'type': 'forge:ore_shapeless', 'ingredients': ings, 'result': res}
            json.dump(out, open(f'{rdir}/{name}.json', 'w'), indent=1)
    for t, lst in machine.items():
        write_json(f'machine_recipes/{t}.json', lst)
        log('machine recipes', t, len(lst))
    write_json('legacy/smelting.json', smelt)

def to_forge(i):
    if not i:
        return None
    if 'ore' in i:
        return {'type': 'forge:ore_dict', 'ore': i['ore']}
    if 'any' in i:
        return [to_forge(x) for x in i['any']]
    if 'bucket' in i:
        return {'type': 'minecraft:item_nbt', 'item': 'forge:bucketfilled', 'nbt': '{FluidName:"%s",Amount:1000}' % i['bucket']}
    return {'item': i['item'], 'data': i['data']}

# ---------------------------------------------------------------- lang
def lang():
    os.makedirs(f'{OUT}/lang', exist_ok=True)
    for f in glob.glob(f'{SRC_RES}/lang/*.json'):
        code = os.path.basename(f)[:-5].lower()
        d = json.load(open(f))
        lines = []
        for k, v in d.items():
            m = re.fullmatch(r'(block|item)\.oritech\.([a-z0-9_]+)', k)
            if m:
                k = ('tile' if m.group(1) == 'block' else 'item') + f'.oritech.{m.group(2)}.name'
            if not isinstance(v, str):
                continue
            v = v.replace('\n', '\\n')
            lines.append(f'{k}={v}')
        if code == 'en_us':
            lines += ['item.oritech.copper_ingot.name=Copper Ingot', 'tile.oritech.copper_ore.name=Copper Ore', 'tile.oritech.copper_block.name=Block of Copper',
                      'itemGroup.oritech=Oritech Legacy', 'itemGroup.oritech.machines=Oritech Legacy: Machines',
                      'tooltip.oritech.legacy.progress=Progress: %s / %s ticks', 'tooltip.oritech.legacy.burn=Burning: %ss / %ss',
                      'message.oritech.refinery_module.no_refinery=Place this module 1-2 blocks on top of an assembled Refinery',
                      'message.oritech.machine.missing_core=Missing %s machine core(s) - place cores where the red particles are, then right click again']
        open(f'{OUT}/lang/{code}.lang', 'w').write('\n'.join(lines) + '\n')

def main():
    os.makedirs(OUT, exist_ok=True)
    copy_assets()
    special_states()
    shrink_held()
    registries()
    recipes()
    lang()
    write_json('legacy/oredict.json', {k: sorted([list(x) for x in v]) for k, v in sorted(OREDICT.items())})
    open(f'{PROJ}/tools/convert.log', 'w').write('\n'.join(LOG) + '\n')
    print('\n'.join(l for l in LOG if not l.startswith(('drop', 'skip'))))
    print('dropped/skipped lines:', sum(1 for l in LOG if l.startswith(('drop', 'skip'))))

main()
