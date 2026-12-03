# Oritech Legacy (Unofficial 1.12.2 port) — PREVIEW

**[Oritech](https://github.com/Rearth/Oritech)** by **Rearth** — big, animated tech machines — now on **Minecraft 1.12.2**
(Forge / Cleanroom). It uses Oritech's real models, textures, animations and sounds (GeckoLib 3) and Forge Energy (RF),
so it plugs into Mekanism, Ender IO, Immersive Engineering, Thermal and every other FE mod.

> **PREVIEW / beta.** Play-tested in survival (whole tech tree up to the particle accelerator and the reactor), but
> there will be bugs. Please **[report them here](../../issues/new?template=bug_report.md)** — not to Rearth.

> **NOT FOR SALE.** Contains CC BY-NC 4.0 art (ArtOfTecharium). Free to share, never to sell or paywall.

![Refinery](docs/images/01_refinery_fluxite_glass_levels.png)

## Screenshots
| | |
|---|---|
| ![Factory line](docs/images/08_factory_furnace_centrifuge_fragmentforge.png) | ![Laser powering the Atomic Forge](docs/images/04_laser_powers_atomic_forge.png) |
| ![Machine paints](docs/images/07_paint_white_forge_camo_generators.png) | ![Block Destroyer frame](docs/images/05_destroyer_frame_working.png) |
| ![Portable laser](docs/images/10_portable_laser_shot.png) | ![Spawner controller](docs/images/15_spawner_controller_cage.png) |
| ![Reactor meltdown](docs/images/21_reactor_meltdown.png) | |

## Features (v0.4)
| | |
|---|---|
| Machines (animated) | Pulverizer, Powered Furnace, Assembler, Foundry, Centrifuge (item mode + fluid mode with the Fluid Addon), Fragment Forge, **Refinery** (+ up to 2 Refinery Modules stacked on top), **Industrial Chiller** (cooler) |
| Generators (animated) | Basic Generator (furnace fuel), Bio Generator (biomass), Lava Generator (lava), **Fuel Generator** (oil, heavy oil, naphtha, diesel, turbofuel), **Steam Engine** (steam -> RF + water, chains with engines in a row) |
| Fluids | Crude oil, heavy oil, diesel, light naphtha, turbofuel, biofuel, sulfuric acid, silicon wash, mineral slurry, sheol fire, strange matter, steam - with Forge buckets and fluid blocks. Shared Forge names, so other mods' oil/steam/diesel work too |
| Oil springs | Oritech oil wells: a ball of oil deep underground with a column up and a small fountain on the surface (1 in 120 chunks, deserts more) |
| Machine addons | Speed, Efficiency, Ultimate, Processing (extra chamber), Capacitor, Acceptor, Fluid, Machine Extender, Power Bank Extender, Steam Boiler. Place them on a machine's addon slot (floor/wall/ceiling); stats add up like Oritech |
| Multiblocks | Machine Cores tier 1-7; right-click the machine with cores to auto-place them, right-click with an empty hand to assemble. Core tier = how many extenders the machine can use |
| Energy | Small energy storage (1,000,000 RF, 5,000 RF/t, output = the face that pointed at you, wrench to turn) |
| Energy (new in 0.3) | **Big Solar Panel** (3x3 multiblock, 32 RF/t x core tier in sunlight, folds at night, tilts after the sun, power out below), **Large Energy Storage** (20M RF, 10k RF/t, output = front, capacitor addons on its sides, charges an item), **Equipment Charger** (charges RF items, fills fluid items from a 16 B tank) |
| Enderic laser (new) | Laser arm on the floor (core = head above, addon slot below). **Target Designator**: right-click a block, then the laser. It breaks blocks (drops into its 3 slots), or pours RF into any energy block, the Deep Drill and the Atomic Forge. Addons: quarry (area), yield (fortune / looting), silk touch, hunter (shoots mobs, charges players' energy chestplates, powers creepers; designator cycles hostile / neutral / all), crop filter |
| Laser machines (new) | **Atomic Forge** (3x3, 1-tick recipes once the laser filled it: computing engines, AI chips, duratium, gem dusts...), **Deep Drill** (3x3x3, mines the resource nodes under it forever) |
| World (new) | **Resource nodes** (11 kinds) in the top bedrock layer under a pool of oil / heavy oil / turbofuel, with an ore boulder on the surface above (1 in 350 / 380 / 500 chunks) |
| Interaction (new) | **Pump** (lowers a trunk, flood-fills the lake, 1 B / 5 ticks, water counts as infinite; pipes pull from it), **Tree Cutter** (cuts the whole tree behind it, 6 slots) |
| Tools & armor (new) | **Hand drill** and **chainsaw** (10,000 RF, netherite tier, sneak-mine a log = whole tree), **Exosuit** (helmet night vision, chestplate 5M RF back storage that charges your items, leggings +20% speed, boots no fall damage), **Jetpack** and **Exo Jetpack** (hold jump in the air, RF or turbofuel x2.5) |
| Paint (new) | 9 Oritech machine paints: sneak + right-click a machine to recolor it (refineries are fluxite by default, like Oritech) |
| Fluid storage | Portable Tank (256 buckets, drains into a tank below, keeps its fluid when broken) |
| Pipes | Item, fluid and energy pipes. Right-click a pipe arm that touches a machine to toggle **extract** (motor on item pipes). Rates as Oritech: 8 items / 5 ticks, 500 mB / 3 ticks, 10,000 RF/t |
| Materials | ~100 Oritech items, metal blocks, Industrial Support Beam, nickel / platinum / uranium / copper ores |
| Recipes | Oritech's own crafting, smelting and machine recipes, converted (tags -> ore dictionary, filled buckets -> Forge buckets) |

New in 0.4 (phase 4):
| | |
|---|---|
| Particle accelerator | **Particle Accelerator** (controller), **Guide Rings** (right-click turns the front end left / right; a redstone signal switches a bent ring straight), **Linear Motors** (speed +1 per pass for speed x 10 RF), **Sensor** (comparator = speed), **Tachyon Absorber** (collects collision energy, outputs behind it). Two particles meeting = particle collision recipes (overcharged crystal, diamond, fluxite, platinum dust, plutonium, enderic compound, elytra, nether star). Pearls at 10,000 = end portal, fire charges at 5,000 = nether portal, a 15,000 particle hitting a portal = **black hole** |
| Unlocked | Overcharged crystals -> **Deep Drill** and **Ultimate Addon** recipes, **prometheum** (atomic forge) |
| Nuclear reactor | Walls, controller, rods (1 / 2 / 4), heat pipes, condensers + absorber ports (ice), vents, reflectors, fuel ports (uranium / plutonium pellets), energy ports, redstone ports. Oritech's heat / pulse simulation; overheating = explosion |
| Frames | **Machine Frame** rectangles + **Block Destroyer** (quarry / yield / silk touch / crop filter addons), **Block Placer**, **Fertilizer** (water or mineral slurry, bone meal) with the moving tool head |
| Logistics | **Drone Port** (cargo flights 50+ blocks, fluid addon), **Energy Transmission Pole** (designator links, hanging cables), **Superconductor** cable |
| Arcane | **Arcane Catalyst** (souls of dying mobs, enchants past the max level, explodes when over-full), **Stabilized Enchanter** (pick any enchantment, uses catalyst souls + RF), **Spawner Controller** + cage |
| Addons | **Addon Shrinker** packs the addons on it into one **Heart of the Machine** (combi addon) |
| Player | **Augmentation Center** + 3 research stations: 29 augments (health, armor, speed, reach, mining speed, step assist, gravity, flight, night vision, cloak, water breathing, auto-feeder, magnet, ore finder, portal; dwarf / giant have no effect in 1.12) |
| Tools | **Portable Laser** (shots / mining beam), **Electric Mace** (smash + lightning), **Promethium Pickaxe** (3x3 or silk touch) and **Axe** (fells trees), **Boosted Elytra** + **Boosted Exo Elytra** (elytra gliding via Mixin - needs Cleanroom or MixinBooter) |
| Lasers | The enderic laser can now be placed on walls and ceilings |

Still not ported: nukes, ziplines, tainted refinery, redstone / inventory-proxy addons, pipe variants (framed / ducts),
item filter, pipe booster, unstable container, most deco blocks.

**Plastic in survival (two ways, both tested):**
- Bio: Centrifuge + Fluid Addon + water. Packed wheat -> raw biopolymer -> plastic sheet.
- Oil: Refinery (+ modules) on crude oil -> light naphtha. Naphtha bucket + 3 sand -> polymer resin, smelt -> plastic sheet.
Plastic unlocks batteries, energy storage, addons and the rest of the tech tree.

## How to play (first hour)
1. Mine **nickel** (y 8-64) and **copper** ore, smelt them. Steel = 2 iron + 2 coal, electrum = 2 gold + 2 redstone (crafting grid).
2. Magnetic coils (nickel + steel), then a motor. Craft a **Pulverizer** and a **Basic Generator**.
3. Put the generator next to the pulverizer (generators push power into every touching block) and feed it coal.
   Ores in the pulverizer give dust + small dust (9 small dust merge into 1 dust automatically).
4. Multiblock machines (Assembler, Foundry, Powered Furnace, ...) arrive "packaged": hold Machine Cores and
   right-click the machine until all cores are placed, then right-click with an empty hand. Missing spots
   puff red particles.
5. Connect things with pipes. Pipes only pull from a machine when that arm is switched to extract.
6. Plastic: Centrifuge (motors + copper + iron blocks recipe) with a **Fluid Addon** on its side, pour water in with buckets,
   feed packed wheat (9 wheat) -> raw biopolymer, then biopolymer -> plastic sheet.
7. Oil: find an oil spring (black fountain), fill buckets, pour into a **Refinery**. Stack 1-2 **Refinery Modules** on top
   (each needs its own cores) to get the 2nd and 3rd fluid: heavy oil, light naphtha, sulfuric acid. Empty bucket on a
   module = take its fluid. Burn heavy oil / naphtha in a **Fuel Generator**.
8. Addons: place on the machine's addon spot (e.g. the sides of the centrifuge, the back of the pulverizer). The GUI shows
   the new speed / energy use.

9. Solar: place the Big Solar Panel in the open with 15 cores, power comes out of the block **under** its middle.
10. Enderic laser: needs 1 core (it goes on top). Feed it ~128 RF/t. Right-click the target with the Target Designator,
   then right-click the laser with it. Point it at an **Atomic Forge** (3x3, 8 cores) to run its recipes, or at a
   **Deep Drill** standing on resource nodes (find them under the ore boulders in the world, at bedrock).
11. Pump: put it 2+ blocks above a lake (oil works), give it RF, wait for the trunk; a fluid pipe on its side set to
   extract pulls the fluid out.
12. Jetpack: charge it in the Equipment Charger (or fill it with turbofuel buckets there), wear it, jump, then hold jump.

13. Particle accelerator: a loop of Guide Rings (right-click a ring to bend its front end; a corner = one bent ring + one ring
   diagonally next to it), Linear Motors in the straight parts (feed them RF), a Particle Accelerator controller with a ring
   behind it. Put an item in -> it speeds up every motor pass. Long straights before curves let it go faster (the screen tells
   you the curve distance it needs). A second controller on the same loop, filled once the first particle is fast, makes them
   collide: coal dust x2 at 500+ = diamond, fluxite + energite dust at 5,000+ = **overcharged crystal**. A Sensor + comparator
   tells you the speed (redstone lamp trick: 12 dust from the comparator lights only above 5,000).
14. Frames: an empty rectangle of Machine Frames with the Destroyer / Placer / Fertilizer right behind it (touching the frame),
   right-click the machine to start. Quarry addons make the destroyer dig down (x8 per addon).
15. Reactor: a box of Reactor Walls, rods inside in full columns with a Fuel Port on top (uranium pellets), vents / heat pipes /
   condensers (+ Absorber Port with ice) next to the rods, Energy Port in the wall, controller in the wall -> right-click it.
   Without cooling it overheats and explodes after 30 s.
16. Arcane: kill mobs near an Arcane Catalyst (souls). Max-level book + item in the catalyst = one level more per few souls,
   even past the normal maximum. The Stabilized Enchanter needs several catalysts with souls around it.
17. Drone ports / power poles: link them with the Target Designator (50+ blocks apart). Put poles up on beams - their cables
   sag 5% of the distance.
18. Augments: Augmentation Center + a Research Station on its slot; research uses items from the center and your inventory,
   then Apply installs it into you (it stays after death).

## Config (Mods > Oritech Legacy > Config, or config/oritech.cfg)
- `client.deployAnimations` (default on): the unfold/assembly animation when a machine is placed or assembled.
  Turn it **off** for a more realistic look - machines then go straight to their idle pose. Working animations
  (arms, presses, fans, saws) always play.
- `client.machineSounds`: sounds baked into the animations.
- `world.*Veins`: ore generation per ore (copper can be turned off if another mod gives copper).
- `world.oilSpringChance` (1 in N chunks, 0 = off) and `world.oilFountains`.
- `world.nodeCommonChance` / `nodeOtherChance` / `nodeRareChance`: resource node fields (1 in N chunks, 0 = off).

## Requirements
- Minecraft **1.12.2** with **Forge 14.23.5.2860+** or **[Cleanroom](https://github.com/CleanroomMC/Cleanroom)**
- **[GeckoLib 3.0.30 for 1.12.2](https://www.curseforge.com/minecraft/mc-mods/geckolib)**
- Boosted Elytra gliding needs Cleanroom or **[MixinBooter](https://www.curseforge.com/minecraft/mc-mods/mixin-booter)**
- Optional: [JEI](https://www.curseforge.com/minecraft/mc-mods/jei) (recipe categories for every machine)

## Known issues
- Not ported yet: nukes, ziplines, tainted refinery, redstone / inventory-proxy addons, pipe variants, item filter,
  pipe booster, unstable container, most deco blocks.
- Dwarf / giant augments have no effect on 1.12.
- ~60+ new block ids: big packs should use RoughlyEnoughIDs / JustEnoughIDs. If your pack already has plenty of copper,
  set `copperVeins=0` in `config/oritech.cfg`.
- Not tested on a dedicated multiplayer server yet.

## Please report bugs!
Found something broken? **[Open an issue](../../issues/new?template=bug_report.md)** with your log
(`logs/latest.log`) and mod list. Every report helps.

## Credits & license
- **[Oritech](https://github.com/Rearth/Oritech)** by **Rearth** and contributors — code and Oritech's own art **CC0 1.0**.
- **ArtOfTecharium** (Ycar, Gecko and the Techarium team) — **CC BY-NC 4.0** (non-commercial) models / textures;
  **malcolmriley/unused-textures** — CC BY 4.0; more artists and freesound.org sounds listed in `NOTICE.md`.
- This port's code: CC0 1.0. Oritech's authors are not affiliated with this port.
- Made with AI (Claude Opus 5.5), directed by Josie. Built with Claude Code and Blockbench.
