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
| `ir`       | Java              | Typed intermediate representation: sealed interfaces and records. No logic. | M1 subset |
| `frontend` | Scala 3           | Fixed-format lexer, COPY/REPLACE preprocessing, parser, PIC typing. Emits `ir`. | M1 subset |
| `runtime`  | Java              | Storage and data representation: decimals, overlays, collation, MOVE and arithmetic rules. | fields over bytes, `MOVE`, what `DISPLAY` shows |
| `engine`   | Java              | Interprets `ir` over `runtime`: control flow, file I/O, SORT. | M1 subset |
| `oracle`   | Java              | GnuCOBOL harness, program and data generators, byte differ, seed shrinker. | harness, byte differ |
| `jobs`     | Java              | Step chains as DAGs, condition codes, checkpoint/restart, crash injection, Airflow export. | not started |
| `shadow`   | Java, Spring Boot | Side-by-side reconciliation service and performance lab. | not started |
| `cli`      | Java              | `run`, `diff`, `replay --seed`. | `run` and `diff` |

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

## Tests

- **Unit tests** live next to each module's code.
- **Corpus tests** read COBOL programs under `corpus/`. Programs under
  `corpus/<milestone>/accepted/` must compile. Programs under
  `corpus/<milestone>/rejected/` must be rejected with the diagnostic their test lists.
  The build passes the corpus location to tests in the system property
  `cobolparity.corpus`.
- **Oracle tests** need GnuCOBOL and are tagged `oracle`. `DifferentialTest` runs every accepted
  corpus program on both sides and compares standard output and exit code, byte for
  byte. On a mismatch it prints a hex dump and the command that repeats the comparison.
  `StoredBytesTest` compares the bytes the data items hold, which `DISPLAY` does not always show.
  `TransportTest` proves that the launchers change no byte on the way. When GnuCOBOL is missing
  these tests fail; only `-PskipOracle` leaves them out of a run.

## Build

- Gradle with the Kotlin DSL and a committed wrapper. Every dependency version is pinned
  in `gradle/libs.versions.toml`.
- Shared settings live in convention plugins under `build-logic/`:
  - `cobolparity.java-conventions`: Java 21 toolchain, `-Xlint:all -Werror`, JUnit Platform
    and the `oracle` tag switch.
  - `cobolparity.scala-conventions`: adds Scala 3 with `-Werror -deprecation -feature
    -unchecked`.
- Decisions are recorded in `docs/adr/NNNN-title.md`.
