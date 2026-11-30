# YENS level generator

A **grammar-based constructive generator** with a **pacing curve**. A weighted grammar decides the
structure of a level and the order of its tension and release. Hand-designed, parameterised chunks
build the geometry. A structural validator checks each level and triggers a regeneration if needed.

## Running it

From the repository root (the game loads its sprites from `./img`):

```bash
javac -d out $(find src -name "*.java")
java -cp out GenerateYENSLevels                      # writes levels/YENS/lvl-1..20.txt + generation_log.csv
java -cp out GenerateYENSLevels --watch 3            # same, then watch the A* agent play lvl-3
```

| Option | Default | Meaning |
|---|---|---|
| `--count N` | 20 | number of levels |
| `--seed S` | 387 | base seed; level *i* uses seed `S + i` |
| `--width W` | 150 | level width in tiles (minimum 60) |
| `--difficulty D` | 1.0 | scales the difficulty curve (0.5 = easy, 1.4 = hard) |
| `--out DIR` | `levels/YENS` | output folder |
| `--watch I` | none | after generating, watch the A* agent play level *I* |

The same seed, width and difficulty always give the same level, byte for byte. The shipped
levels in `levels/YENS` come from the default command above.

You can also use the generator from code, like the other framework generators:

```java
MarioLevelGenerator g = new levelGenerators.YENS.LevelGenerator(42);        // seeded
String level = g.getGeneratedLevel(new MarioLevelModel(150, 16), new MarioTimer(5 * 60 * 1000));
```

## How it works

### 1. Plan: expand the pacing grammar ([Grammar.java](Grammar.java))

```
LEVEL     -> intro BODY outro
BODY      -> SECTION BODY | ε                         (repeat until the width budget is used)
SECTION   -> BUILDUP CHALLENGE RELEASE                 w=4
           | CHALLENGE RELEASE                         w=2
           | BUILDUP CHALLENGE CHALLENGE RELEASE       w=2, progress ≥ 0.35
BUILDUP   -> flat (2) | enemies (3) | hill (1)
CHALLENGE -> gap (3) | pipes (3) | stairs (2) | enemy_wave (2) | hill (1)
           | islands (2, progress ≥ 0.30) | stair_gap (2, progress ≥ 0.45)
RELEASE   -> reward (3) | flat reward (2) | hill (1) | flat (1)
```

UPPERCASE symbols are non-terminals and lowercase symbols are chunks. Each production has a
weight and a minimum *progress* (how far into the level it is, from 0 to 1). This means harder
structures and "double challenge" sections only appear later in a level.

### 2. Build: chunks + difficulty curve ([Chunks.java](Chunks.java), [LevelBuilder.java](LevelBuilder.java))

Each terminal chunk writes a short piece of level, left to right. Its parameters are randomised
and scaled by a difficulty value `d` in [0, 1]:

```
d = clamp( (0.10 + 0.80·progress + roleOffset + noise(±0.05)) · difficultyScale )
roleOffset: BUILDUP −0.05, CHALLENGE +0.10, RELEASE −0.15
```

So difficulty rises across the level, but it dips after every challenge (tension, then release).
Examples of what `d` controls: gap width (2 → 4), pipe height (2–3 → 2–4), piranha-plant chance,
enemy count, and enemy type. Koopas appear above d=0.2, red koopas above 0.35, wings above 0.45
and spikies above 0.6. It also controls the number of islands and whether stair pits appear.

| Chunk | What it builds |
|---|---|
| `intro` | safe flat start with a guaranteed mushroom block |
| `flat` | 3–6 tiles of breathing room |
| `enemies` | flat stretch with 1–2 enemies |
| `enemy_wave` | longer stretch, 2–4 enemies (at most 2 side by side, at most 1 spiky), sometimes under bricks |
| `gap` | one pit, may change ground height across it, optional coin arc |
| `islands` | 1–3 pits separated by small ground islands |
| `pipes` | 1–3 pipes, possibly piranha pipes, maybe an enemy between them |
| `stairs` | block pyramid (up / plateau / down or a cliff drop) |
| `stair_gap` | classic stairs – pit – stairs |
| `hill` | raised plateau or valley; sometimes a permanent change of ground height |
| `reward` | coin rows, a block row (maybe two layers), or spaced `?` blocks |
| `outro` | final staircase and the flag |

**Playability and fairness rules** are enforced while building. The constants are at the top of
`LevelBuilder`:
- Pits are at most 4 wide. Across a pit, the far side is at most 1 tile higher, and only when the pit is 3 or narrower.
- A step up without a pit is at most 4 tiles, the same as the tallest pipe in SMB level 1-1.
- No enemies spawn within 10 tiles of Mario's start or within 3 tiles of a pit edge. Enemies are placed after the whole level exists, so this rule can see later columns.
- Every chunk ends on flat ground. Floating blocks always leave 3 tiles of headroom.
- One mushroom block is guaranteed in the intro.

### 3. Test: structural validator ([LevelValidator.java](LevelValidator.java))

`LevelValidator.validate(String level)` is public and works on **any** level string. It walks
the floor profile from `M` to `F` and checks pit widths, step heights, headroom, the start safe
zone, and that there is exactly one `M` and one `F`. If a level fails, the generator rebuilds it
from the same random stream (up to 50 tries), so the result stays reproducible. The chunk rules
are strict enough that, across 2000 seeds, every level passed on the first try. The validator is
a cheap filter, not a proof of beatability: agent playthroughs remain the real test. In a quick
check, the Robin Baumgarten A* agent beat 30 of 30 levels.

### Output for analytics

`generation_log.csv` records the seed, the settings and the **derivation** of every level: the
chunks actually built, in order, with their difficulty. For example:
`intro@0.00 enemies@0.12 gap@0.31 reward@0.05 … outro@0.00`. You can compute chunk frequencies
and difficulty curves from it without re-parsing the level files.

## Extending it (open tasks)

To add a chunk: write a `static void myChunk(LevelBuilder b, double d)` in `Chunks.java`,
`register` it in `Chunks.all()` with an upper bound on its width, and add it to a production in
`Grammar.standard()`. The generator refuses to start if the grammar names a chunk that isn't
registered. Follow the contract in [Chunk.java](Chunk.java): start at `b.x`, end on at least 2
flat ground tiles, and stay within `maxWidth`.

Not done yet. Each is a self-contained task:

1. **`bullet_tower` chunk.** Bullet Bill cannons (`*`) stacked 1–3 high on the ground, using
   `b.stack(MarioLevelModel.BULLET_BILL, h)`. Add it under `CHALLENGE` with a minimum progress of about
   0.4. The validator already treats `*` as solid, so a tower is checked like a step.
2. **`platforms` chunk.** Jump-through platforms (`%`, with `|` drawn underneath as supports) that
   cross a pit wider than `MAX_GAP`. This also needs `LevelValidator.floorTop`/`validate` to
   accept a `%` platform as a landing spot, otherwise those pits will be rejected.
3. **More pacing curves.** `LevelGenerator.difficulty()` is a linear ramp. Try a sawtooth or a
   two-peak curve, and expose the choice as a CLI option, so you can compare them in the analysis.
4. **Tuning.** Adjust the grammar weights and the chunk parameters using the beatability and
   variety results from the testing and analytics scripts.


## Playability Testing

The `PlayabilityTest.java` script tests the generated YENS levels using the Robin Baumgarten A* agent. Each level is tested three times without rendering the game, and the results are saved to `levels/YENS/playability_results.csv`.

To run the tests from the repository root:

```bash
javac -d out $(find src -name "*.java")
java -cp out PlayabilityTest
```

The script checks structural validity and records the game outcome, completion percentage, remaining time, damage taken, jumps, kills, and coins collected.

In our latest test, all 20 generated levels passed structural validation, and the AI successfully completed all 60 playthroughs (100% win rate), with an average of 9.17 jumps and 0.05 damage events per run.

These results provide evidence of AI playability, although they do not guarantee that every level is equally difficult or fair for human players.