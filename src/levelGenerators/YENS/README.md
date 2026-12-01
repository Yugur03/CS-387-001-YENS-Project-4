# YENS Level Generator

A **grammar-based constructive level generator** with a **pacing curve** for the Mario AI framework. A weighted grammar plans level structure and tension-and-release pacing, parameterized chunks build geometry from left to right under fairness constraints, and a structural validator checks each level (retrying deterministically from the seed if needed).

## Setup and Running

Run commands from the **repository root** so relative paths like `./img` and `levels/YENS` resolve properly.

### Compile & Generate (macOS / Linux / Git Bash)

```bash
mkdir -p out
javac -d out $(find src -name "*.java")

# Generate 20 levels
java -cp out GenerateYENSLevels

# Generate levels, then watch the A* agent play level 3
java -cp out GenerateYENSLevels --watch 3
```

### Compile & Generate (Windows PowerShell)

```powershell
mkdir -p out
Get-ChildItem -Path src -Filter *.java -Recurse | ForEach-Object { $_.FullName } | Set-Content -Encoding Ascii sources.txt
javac -d out "@sources.txt"

# Generate 20 levels
java -cp out GenerateYENSLevels --count 20 --difficulty 1.0

Remove-Item sources.txt -ErrorAction SilentlyContinue
```

### CLI Options (`GenerateYENSLevels`)

| Option | Default | Meaning |
|---|---|---|
| `--count N` | `20` | Number of levels to generate |
| `--seed S` | `387` | Base seed; level *i* uses seed `S + i` |
| `--width W` | `150` | Level width in tiles (minimum 60) |
| `--difficulty D` | `1.0` | Scales the difficulty curve (e.g., `0.5` = easier, `1.2–1.4` = harder) |
| `--out DIR` | `levels/YENS` | Output directory |
| `--watch I` | None | Watch the A* agent play level `I` after generation |

Deterministic runs with the same seed, width, and difficulty produce identical levels byte for byte.

You can also invoke `new levelGenerators.YENS.LevelGenerator(seed)` directly from Java code via `MarioLevelGenerator`.

## How the Algorithm Works

### 1. Plan: Pacing Grammar (`Grammar.java`)

A weighted grammar expands non-terminals into a sequence of terminal chunks from intro to outro using tension-and-release sections:

- `BUILDUP CHALLENGE RELEASE`
- `CHALLENGE RELEASE`
- `BUILDUP CHALLENGE CHALLENGE RELEASE` (when progress >= 0.35)

Productions carry weights and minimum progress gates (0 to 1), so harder elements appear later in a level.

**Available chunk types by role:**

| Role | Chunks | Progress Gate |
|---|---|---|
| BUILDUP | `flat`, `enemies`, `hill` | None |
| CHALLENGE | `gap`, `pipes`, `stairs`, `enemy_wave`, `hill` | None |
| CHALLENGE | `cannons` | >= 0.25 |
| CHALLENGE | `islands` | >= 0.30 |
| CHALLENGE | `stair_gap` | >= 0.45 |
| RELEASE | `reward`, `flat reward`, `hill`, `flat2` | None |

### 2. Build: Parameterized Chunks and Difficulty Curve (`Chunks.java`, `LevelBuilder.java`)

Each chunk is written from left to right using a clamped difficulty value \(d \in [0,1]\):

$$
d = \text{clamp}\left((0.10 + 0.80 \cdot \text{progress} + \text{roleOffset} + \text{noise}(\pm 0.05)) \cdot \text{difficultyScale}\right)
$$

Where `roleOffset` is:

- `-0.05` for BUILDUP
- `+0.10` for CHALLENGE
- `-0.15` for RELEASE

Higher values of `d` scale features such as gap width, pipe height, piranha plants, enemy counts and types, and cannon stacks.

**Chunk Library:**

| Chunk | What It Builds |
|---|---|
| `intro` | Safe flat start with a guaranteed mushroom block |
| `flat` | 3–6 tiles of flat ground |
| `enemies` | Flat stretch with 1–2 enemies |
| `enemy_wave` | 2–4 enemies (at most 2 side by side and at most 1 spiky), sometimes under blocks |
| `gap` | Single pit, optional height change across it, and optional coin arc |
| `islands` | 1–3 pits separated by small ground islands |
| `pipes` | 1–3 pipes, optional piranha plants, and an optional enemy between pipes |
| `stairs` | Block pyramid or cliff drop |
| `stair_gap` | Stairs–pit–stairs sequence |
| `hill` | Raised plateau/valley or permanent ground height change |
| `reward` | Coin rows, block rows, or spaced ? blocks |
| `cannons` | 1–3 Bullet Bill cannons (`*`) of height 1–3, optionally with an enemy between them |
| `outro` | Final staircase and goal flag (`F`) |

`LevelBuilder` enforces playability and fairness constraints while building, including:

- Pit width limits
- Maximum vertical step heights
- Headroom above blocks
- Flat chunk endings
- A safe zone near Mario's start (`M`)
- Post-layout enemy placement away from the start and pit edges

### 3. Test: Structural Validation and Analytics (`LevelValidator.java`)

`LevelValidator.validate(level)` checks structural rules along the floor from `M` to `F`, including:

- Exactly one `M` and one `F`
- Pit widths
- Step heights
- Headroom
- Start clearance

If validation fails, the generator retries up to 50 times using the deterministic random stream.

## What We Built, Contributions, and Remaining Work

### Added & Verified: Cannons (`*`)

Implemented Bullet Bill cannon placement in `LevelBuilder.java`, the `cannons` chunk in `Chunks.java` (registered in `Chunks.all()`), and `"cannons"` in `Grammar.java` (`CHALLENGE`, progress >= 0.25).

Tested batches from the repository root:

- `--count 10 --difficulty 1.0`
- `--count 25 --difficulty 1.2`

Verified `*` tiles in `lvl-*.txt` and `generation_log.csv`, and inspected gameplay using `--watch` and `PlayLevel`.


### Open Tasks

- **Jump-through platforms:** Implement `%` platforms with `|` supports and validator landing support.
- **Additional pacing/difficulty curves:** Implement additional curves in `LevelGenerator.difficulty()`.
- **Parameter and weight tuning:** Tune generation parameters and grammar weights using test results.

## Reproducing Experiments

With the project compiled into `out/`, run the batch generator, playability tests, and statistical reporter from the repository root:

```bash
# Generate 20 levels
java -cp out GenerateYENSLevels --count 20 --seed 387 --width 150 --difficulty 1.0 --out levels/YENS

# Run playability tests
java -cp out PlayabilityTest

# Generate statistical report
java -cp out LevelStatisticalReporter
```

On Windows PowerShell, run the same `java -cp out ...` commands.

### Key Generated Artifacts

| Artifact | Description |
|---|---|
| `levels/YENS/lvl-1.txt` … `lvl-20.txt` | At least 20 loadable level files |
| `levels/YENS/generation_log.csv` | Seeds, parameters, attempt counts, and chunk derivations |
| `levels/YENS/playability_results.csv` | Robin Baumgarten A* agent runs: win/completion, damage, jumps, kills, coins, and time |
| `levels/YENS/level_statistical_report.csv` | Tile counts per level, including `*` cannon tiles |

## Third-Party Code and Libraries

- **Mario AI Framework (`engine.*`):** Game engine, level model (`MarioLevelModel`), sprites/tiles, and rendering (`./img`).
- **Robin Baumgarten's A* Agent (`agents.robinBaumgarten.Agent`):** Autonomous playability-testing agent used by `--watch` and `PlayabilityTest`.
- **Java Standard Library:** Standard JDK APIs used for compilation and execution.