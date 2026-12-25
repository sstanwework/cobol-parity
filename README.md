# cobol-parity

[![ci](https://github.com/sstanwework/cobol-parity/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/sstanwework/cobol-parity/actions/workflows/ci.yml)

cobol-parity runs a declared subset of COBOL on the JVM. One rule defines the project: for
every program inside the subset, the output must be byte-identical to GnuCOBOL's.

GnuCOBOL, pinned to one exact version, is the oracle. Nothing here relies on a manual or on
memory for what COBOL should do. Each behaviour is probed on the oracle first, then
implemented, then checked by running the same program on both sides and comparing every byte.
Nothing is trimmed or normalised: one different space or line ending is a failure.

## What works today

The subset is deliberately small:

- elementary `WORKING-STORAGE` items: `PIC X`, `9` and `S9`, `V` for decimal places, `VALUE`
- records: groups at levels 02 to 49, `FILLER`, `REDEFINES`, tables with `OCCURS`, qualified names,
  subscripts, reference modification and `INITIALIZE`
- `MOVE` of items, literals, `SPACE` and `ZERO` between every pairing GnuCOBOL compiles
- `ADD`, `SUBTRACT`, `MULTIPLY`, `DIVIDE` and `COMPUTE`, with `GIVING`, `REMAINDER`, `ROUNDED` and the
  `SIZE ERROR` phrases, calculated with exact decimals
- `IF` and `EVALUATE` with comparisons, class and sign conditions, condition names (level 88), and `SET`
- paragraphs and sections, `PERFORM` in all its forms, `GO TO` with `DEPENDING ON`, and `EXIT`
- `DISPLAY` of items and literals, and `STOP RUN`
- fixed-format source: sequence numbers, comment lines, literals continued across lines

That is enough for a program like this one, which prints `REFUND  -00042.50`:

```cobol
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-REFUND.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01 WS-TEXT    PIC X(8) VALUE "REFUND".
       01 WS-AMOUNT  PIC S9(5)V99.
       PROCEDURE DIVISION.
           MOVE -42.5 TO WS-AMOUNT.
           DISPLAY WS-TEXT WS-AMOUNT.
           STOP RUN.
```

There is no `CALL` and no file handling yet. A program that uses anything outside the subset is
rejected at compile time, with the construct and its line. It is never run approximately:

```
corpus/m0/rejected/display-upon.cbl: line 6: unsupported: DISPLAY UPON
```

[docs/conformance.md](docs/conformance.md) has the exact list of what is supported and what is
rejected. A program that does not end is stopped after 100 million steps, with a message. So is a
run that reaches a point where GnuCOBOL's result is not defined, such as the 255th open `PERFORM` or a
byte outside its record. `diff` stops a run that writes 32 MiB (33,554,432 bytes) of output, on
either side, and GnuCOBOL's run after 20 seconds, and returns 2.

## How it is verified

- **Oracle lock.** [oracle/oracle.lock](oracle/oracle.lock) pins the Ubuntu version, the
  GnuCOBOL package version and the compiler's version line. The oracle tests compare these with
  what is installed and fail on any difference. If GnuCOBOL is missing they fail too; they never
  skip.
- **Differential test.** Every program under `corpus/<milestone>/accepted/` runs on GnuCOBOL and on
  cobol-parity. Standard output and exit code must match byte for byte. A mismatch prints a hex
  dump and the command to repeat it. A second test compares the bytes the data items hold.
- **Generated programs.** A seed gives the same program on every machine. `check` compares 300 of
  them, and each rule in the [semantics notes](docs/semantics-notes.md) must change the result of at
  least 35. A nightly run compares 5,000 new ones and 1,000 long, realistic ones. One command
  reduces a failing program to a few lines.
- **Transport test.** On Windows, GnuCOBOL runs inside WSL. This test sends all 256 byte values
  in each direction, to prove that nothing on the way changes a byte.

## Prerequisites

You need Git, JDK 21 and, for the oracle, GnuCOBOL from the Ubuntu 24.04 `gnucobol3` package.
The build downloads everything else on its first run, which takes a few minutes.

**Windows.** GnuCOBOL runs in WSL 2. In PowerShell:

```powershell
wsl --install -d Ubuntu-24.04
wsl -d Ubuntu-24.04 -u root -- apt update
wsl -d Ubuntu-24.04 -u root -- apt install -y gnucobol3
```

The first command asks for a Linux user name and password. If WSL says that virtualization is
not enabled, restart Windows and try again.

**Linux.** On Ubuntu 24.04:

```sh
sudo apt update
sudo apt install -y openjdk-21-jdk-headless gnucobol3
```

The oracle tests need exactly this Ubuntu version, because the lock pins it.

## Quick start

```sh
git clone https://github.com/sstanwework/cobol-parity.git
cd cobol-parity
```

Run a program, compare it, compare 1,000 generated ones, run every test (on Windows, `.\gradlew`):

```sh
./gradlew -q :cli:run --args="run corpus/m1/accepted/refund.cbl"
./gradlew -q :cli:run --args="diff corpus/m1/accepted/refund.cbl"
./gradlew -q :cli:run --args="fuzz --start-seed 1 --count 1000"
./gradlew check
```

The first prints `REFUND  -00042.50`, the second `identical: 18 bytes of standard output, exit code 0`.
Without GnuCOBOL, `./gradlew test -PskipOracle` runs the tests that do not need it.

## Roadmap

Each milestone grows the subset by one area, probed on the oracle first. The planned ones come in
the order shown.

| Milestone | What it brings | State |
|-----------|----------------|-------|
| M0 | Fixed-format source, `DISPLAY` of literals, `STOP RUN`, the oracle harness and `diff` | done |
| M1 | Elementary items with `PIC` and `VALUE`, and `MOVE` | done |
| M2 | Generated programs: `fuzz`, `replay`, `shrink` and rule coverage | done |
| M3 | Arithmetic with exact decimals, `ROUNDED` and `SIZE ERROR` | done |
| M4 | Conditions, `IF`, `EVALUATE`, condition names and `SET` | done |
| M5 | Paragraphs and sections, `PERFORM`, `GO TO` and `EXIT` | done |
| M6 | Records and tables: groups, `REDEFINES`, `OCCURS`, subscripts, reference modification, `INITIALIZE` | done |
| M7 | Files and `SORT` | planned |
| M8 | A job layer: chains of steps with checkpoint and restart | planned |
| M9 | Shadow run: a service that compares two systems side by side | planned |

## More

- [docs/architecture.md](docs/architecture.md): the modules and how they fit together
- [docs/semantics-notes.md](docs/semantics-notes.md): what GnuCOBOL turned out to do
- [docs/adr/](docs/adr): decisions and their reasons
- [CONTRIBUTING.md](CONTRIBUTING.md): ground rules, adding a construct, handling a failing seed

## Licence

Licensed under the [Apache License 2.0](LICENSE).
