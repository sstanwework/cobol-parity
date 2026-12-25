# Architecture

cobol-parity is a JVM batch runtime for a declared subset of COBOL. Correctness is defined
by an oracle: for any program and input inside the supported subset, our output must be
byte-identical to what GnuCOBOL produces. GnuCOBOL runs at a pinned version, with pinned
flags: directly on Linux, and through WSL on Windows
([ADR-0002](adr/0002-oracle-native-package-and-wsl.md)).

## Data flow

```
source bytes ──► frontend ──► ir ──► engine (+ runtime) ──► output bytes
                (Scala 3)   (Java)        (Java)                 │
                                                                 ▼
source bytes ──► oracle: pinned GnuCOBOL package ──► output bytes ──► byte differ
```

The same source bytes go to both sides, and the two outputs are compared byte for byte.

## Modules

Gradle multi-module build. A module depends only on modules above it in this table.

| Module     | Language          | Responsibility | State |
|------------|-------------------|----------------|-------|
| `ir`       | Java              | Typed intermediate representation: sealed interfaces and records. No logic. | M6 subset |
| `frontend` | Scala 3           | Fixed-format lexer, COPY/REPLACE preprocessing, parser, PIC typing. Emits `ir`. | M6 subset |
| `runtime`  | Java              | Storage and data representation: decimals, overlays, collation, MOVE and arithmetic rules. | fields over bytes, `MOVE` of items and groups, exact decimals, comparing, character classes, what `DISPLAY` shows |
| `engine`   | Java              | Interprets `ir` over `runtime`: control flow, file I/O, SORT. | M6 subset |
| `oracle`   | Java              | GnuCOBOL harness, program and data generators, byte differ, seed shrinker. | harness, byte differ, program generator, fuzz runner, shrinker, rule coverage |
| `jobs`     | Java              | Step chains as DAGs, condition codes, checkpoint/restart, crash injection, Airflow export. | not started |
| `shadow`   | Java, Spring Boot | Side-by-side reconciliation service and performance lab. | not started |
| `cli`      | Java              | `run`, `diff`, `fuzz`, `replay`, `shrink`, `coverage`. | all six |

Modules marked "not started" contain only a README until their first feature lands.

## Front end

`frontend` turns source bytes into `ir` in one pass, and reads tokens on demand. When a
program contains several constructs outside the subset, the first one in source order is
reported.

- **Reference format.** Columns 1-6 are the sequence area, column 7 is the indicator, and
  columns 8-72 are program text (area A is 8-11, area B is 12-72). Everything from column
  73 on is ignored. Lines end at LF.
- **Bytes.** Source is read as bytes and mapped one-to-one onto chars (ISO-8859-1), so a
  literal in the IR holds exactly its source bytes. No charset or line-ending conversion
  happens anywhere between source and output.
- **Rejection.** A construct outside the subset raises `UnsupportedFeatureException`,
  carrying an `UnsupportedFeature(construct, line)`. Nothing outside the subset is
  approximated.

## Arithmetic

[ADR-0005](adr/0005-exact-decimal-arithmetic.md) has the reasons. No step uses binary floating point.

- `frontend` turns the five statements into three of `ir`: `Compute`, `Update` and `DivideWithRemainder`.
  It calculates an operation on two literals itself, because `cobc` does, and follows which items can hold
  a byte that GnuCOBOL cannot read as a digit.
- `runtime` reads a field as an exact decimal, divides with the precision of GnuCOBOL, and cuts or
  rounds the result to the decimals of its receiver. Then it stores the digits with the rules of `MOVE`.
- `engine` calculates an expression, stores into each receiver and runs the `SIZE ERROR` phrase.

## Conditions

[ADR-0006](adr/0006-conditions.md) has the reasons.

- `frontend` reads a condition from left to right with a stack, as GnuCOBOL does. Only that gives the parts
  that are left out, as in `NOT A = 5 OR 6`, the same meaning. `IF` and `EVALUATE` both become a `Choice`.
  Condition names and sign conditions become comparisons, and `SET` becomes a `Move`.
- `runtime` compares two fields, or a field and a literal, in the ways of GnuCOBOL. Some of them repair the
  sign of a field in storage.
- `engine` tries the branches of a `Choice` in order. It stops reading a condition as soon as the answer is
  certain, because reading can change storage.

## Control flow

[ADR-0007](adr/0007-control-flow.md) has the reasons.

- `frontend` reads a name of a paragraph or section before it knows whether there is one. `Procedures` collects the
  names, and finds out at the end what each of them stands for. A `VARYING` becomes a `Move` and an `Update` for each
  of its items.
- `ir` keeps sections, paragraphs and nested statements as they are written.
- `engine` turns a program into a flat list of `Steps`. A run is a position in this list, the open `PERFORM`s and the
  counters of the loops with `TIMES`. At the end of a paragraph or section only the newest open `PERFORM` can go back,
  as in GnuCOBOL. Two limits stop a run with a `RunStoppedException`: 254 open `PERFORM`s and a number of steps.

## Records and tables

[ADR-0008](adr/0008-records-and-tables.md) has the reasons.

- `frontend` builds a tree of items for each record, works out where each item lies in its record, and resolves names
  qualified by `OF` and `IN`. A record is as large as its largest redefinition. A literal subscript, start or length
  outside its item is rejected, and so is a numeric `MOVE` onto bytes that its sender shares, when both places are
  known at compile time.
- `ir` keeps the records as trees. A `DataReference` points at one item, with its subscripts and reference
  modification.
- `runtime` moves a group as bytes, without converting them, reads subscripts as GnuCOBOL does, and copies text that
  overlaps itself as if the sender were copied first.
- `engine` keeps one byte array per record and finds the place of a reference each time it is used, at the moment
  GnuCOBOL does. A byte outside the record, a negative length, a literal moved into a part longer than its item and a
  numeric `MOVE` onto bytes that its sender shares stop the run with a `RunStoppedException`.

## Tests

- **Unit tests** live next to each module's code.
- **Corpus tests** read COBOL programs under `corpus/`. Programs under
  `corpus/<milestone>/accepted/` must compile. Programs under
  `corpus/<milestone>/rejected/` must be rejected with the diagnostic their test lists.
  Programs under `corpus/<milestone>/stopped/` must compile, and the engine must stop their
  run with the diagnostic `StoppedCorpusTest` lists, because GnuCOBOL's result is not defined.
  They are never compared. The build passes the corpus location to tests in the system property
  `cobolparity.corpus`.
- **Oracle tests** need GnuCOBOL and are tagged `oracle`. `DifferentialTest` runs every accepted
  corpus program on both sides and compares standard output and exit code, byte for
  byte. On a mismatch it prints a hex dump and the command that repeats the comparison.
  `StoredBytesTest` compares the bytes the data items hold, which `DISPLAY` does not always show.
  `TransportTest` proves that the launchers change no byte on the way. When GnuCOBOL is missing
  these tests fail; only `-PskipOracle` leaves them out of a run.
- **The fuzz smoke** is an oracle test too. `FuzzSmokeTest` compares the generated programs of seeds 1
  to 300, with up to 150 statements each, and requires that each rule changes the result of at least 35
  of them.

## Generated programs

[ADR-0004](adr/0004-generated-programs.md) has the reasons. The code is in three packages of `oracle`:

- `generator` turns a seed and a `Recipe` into a `SourceProgram`, a model of items, statements and layout,
  and prints it. Each program is valid by construction. Nothing asks the front end first, so a program
  that either side refuses is a finding. Some statements are drawn one by one. `Passages` writes a few
  that belong together, for rules that such statements hardly ever need, and `LoopPassages` and
  `ParagraphPassages` do the same for loops and paragraphs, and `RecordPassages` for records, with records of
  their own that no other statement uses. `OutlineGenerator` decides where a program has
  headers before its statements are drawn. `Outline` then says what a statement can perform or jump to, so
  that every program ends soon: the way leads forward, a jump back is behind a counter, and the steps that
  a program can take are added up. With the profile `realistic` there are no passages, and the programs are
  long. `SourceReader` turns the text of an accepted program back into the model.
- `fuzz` runs a program on both sides. GnuCOBOL builds it twice, once as it is and once with its storage
  shown wherever the run can end. `SideBySide` compares exit code, output and stored bytes, and reads
  the compiler's warnings. Our side runs first. A program that the engine stops is a finding and never gets to
  GnuCOBOL, and so is one that only GnuCOBOL does not finish in time. `FailureFolder` keeps what a finding needs.
  `Shrinker` makes the model smaller, step by step, while the program fails in the same way and the front end accepts
  it.
- `coverage` counts the programs that exercise each rule. `Rule` lists the ids that
  `semantics-notes.md` gives its rules. `RuleCoverage` finds the rules of one program. It watches the run
  through `RunObserver`, works out what a statement would have done without a rule, and lets `WhatIf` run
  the rest of the program from there. The rule counts if the run ends in another way.

The same seed and generator version give the same bytes on every system. Programs reach GnuCOBOL in
batches of 100, which takes one call of its launcher instead of 200.

`.github/workflows/fuzz.yml` compares 5,000 new programs every night, and 1,000 of the realistic profile.
The start seed of the first part is the number of the run times one million, and that of the second is half a
million higher. The second part runs even if the first one finds something.

## Build

- Gradle with the Kotlin DSL and a committed wrapper. Every dependency version is pinned
  in `gradle/libs.versions.toml`.
- Shared settings live in convention plugins under `build-logic/`:
  - `cobolparity.java-conventions`: Java 21 toolchain, `-Xlint:all -Werror`, JUnit Platform
    and the `oracle` tag switch.
  - `cobolparity.scala-conventions`: adds Scala 3 with `-Werror -deprecation -feature
    -unchecked`.
- Decisions are recorded in `docs/adr/NNNN-title.md`.
