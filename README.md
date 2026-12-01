# Aeroscript

A domain-specific language (DSL) for programming drone flight missions. You write a mission in a small, readable language, and Aeroscript parses it, checks it with static analysis and then runs it, through a full language pipeline built with ANTLR.

## What it does

Aeroscript lets you describe a drone mission as a sequence of instructions — take off, move to a point, wait, land — with variables and arithmetic. The interpreter walks the parse tree and executes each instruction, printing the resulting flight steps.

## Language pipeline

```
.aero source
     ↓
  Lexer        — ANTLR-generated tokenizer
     ↓
  Parser       — builds a parse tree from the grammar
     ↓
 Static analysis — checks the mission before it runs
     ↓
 Interpreter   — visitor that walks the tree and executes instructions
```

The grammar lives in [`AeroScript.g4`](aeroscript_v2/src/main/antlr/AeroScript.g4); ANTLR generates the lexer, parser, and visitor base class from it.

## Language overview

```
TAKEOFF
LET a = 3 * 4
MOVE TO (a, 5) SPEED 2
WAIT 10
LAND
```

**Statements**

| Statement | Description |
|-----------|-------------|
| `TAKEOFF` | Launch the drone |
| `LAND` | Land the drone |
| `MOVE TO (x, y)` | Move to a coordinate. `MOVE TO POINT (x, y)` also works. Optional `SPEED <expr>` and `TIME <expr>` |
| `WAIT <expr>` | Hold for a duration. Optional `TIME <expr>` |
| `LET <name> = <expr>` | Bind a variable |

**Expressions** support arithmetic (`+ - * /`), unary minus, parentheses, variables, numbers, and randomness:

- `RANDOM` — a random value
- `RANDOM [lo, hi]` — a random value in a range
- `POINT (x, y)` — a coordinate

Comments use `// line` or `/* block */`.

## Static analysis

Before a mission runs, the analyzer goes through it statement by statement and keeps track of which variables exist and whether the drone is on the ground or in the air. Values that don't depend on `RANDOM` are worked out ahead of time, so mistakes in the maths are caught too. If there are errors, the mission is not run.

**Errors**

- a variable is used before it is defined with `LET`
- `MOVE` before `TAKEOFF` or after `LAND`
- `TAKEOFF` when already in the air, or `LAND` when already on the ground
- division by zero, also through variables (`LET z = 1 - 1` and then `10 / z`)
- a `RANDOM [lo, hi]` range where the low value is bigger than the high one
- `SPEED` or `TIME` that is 0 or negative, or a negative `WAIT`
- `POINT` used where a number is expected

**Warnings**

- the mission ends with the drone still in the air
- a variable is defined but never used, or defined twice

```
$ ./gradlew run --args="mission.aero"
error on line 2: MOVE while the drone is on the ground, use TAKEOFF first
error on line 4: division by zero
warning on line 4: the mission ends with the drone still in the air, add LAND at the end

Mission not run because of the errors above.
```

The analyzer is in [`analysis/StaticAnalyzer.java`](aeroscript_v2/src/main/java/no/uio/aeroscript/analysis/StaticAnalyzer.java) and has its own tests.

## Tech Stack

- **Java**
- **ANTLR 4** — grammar, lexer, parser, and visitor generation
- **Gradle** — build, test, and packaging (application + shadow plugins)
- **JUnit 5** — tests

## Getting Started

```bash
git clone https://github.com/mbilal1005/Aeroscript_
cd Aeroscript_/aeroscript_v2

# Run the built-in demo
./gradlew run

# Run your own mission file
./gradlew run --args="path/to/program.aero"

# Run the tests
./gradlew test

# Build a runnable JAR
./gradlew shadowJar
```

## Project Structure

```
aeroscript_v2/
├── src/main/antlr/AeroScript.g4          # Language grammar
├── src/main/java/no/uio/aeroscript/
│   ├── Main.java                         # Entry point
│   ├── Interpreter.java                  # Visitor-based interpreter
│   ├── analysis/                         # Static analysis before running
│   ├── ast/                              # AST node definitions
│   ├── runtime/                          # Runtime evaluation
│   └── type/                             # Point, Range, Memory types
└── src/test/java/...                     # JUnit tests
```

---

*Started as a course project in programming language design at the University of Oslo. The static analysis was added after the course.*
