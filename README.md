# cobol-parity

cobol-parity runs a declared subset of COBOL on the JVM. One rule defines the project: for
every program inside the subset, the output must be byte-identical to GnuCOBOL's.

GnuCOBOL, pinned to one exact version, is the oracle. Nothing here relies on a manual or on
memory for what COBOL should do. Each behaviour is probed on the oracle first, then
implemented, then checked by running the same program on both sides and comparing every byte.
Nothing is trimmed or normalised: one different space or line ending is a failure.

## What works today

The subset is deliberately tiny. Milestone M0 covers:

- `IDENTIFICATION DIVISION` with `PROGRAM-ID`, and `PROCEDURE DIVISION`
- `DISPLAY` of one or more alphanumeric literals, with optional `WITH NO ADVANCING`
- `STOP RUN`
- fixed-format source: sequence numbers, comment lines, literals continued across lines

That is enough for a program like this one:

```cobol
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M0-HELLO.
       PROCEDURE DIVISION.
           DISPLAY "HELLO, WORLD".
           STOP RUN.
```

There are no data items, arithmetic, control flow or files yet. A program that uses anything
outside the subset is rejected at compile time, with the construct and its line. It is never
run approximately:

```
corpus/m0/rejected/display-numeric-literal.cbl: line 5: unsupported: numeric literal
```

[docs/conformance.md](docs/conformance.md) has the exact list of what is supported and what is
rejected.

## How it is verified

- **Oracle lock.** [oracle/oracle.lock](oracle/oracle.lock) pins the Ubuntu version, the
  GnuCOBOL package version and the compiler's version line. The oracle tests compare these with
  what is installed and fail on any difference. If GnuCOBOL is missing they fail too; they never
  skip.
- **Differential test.** Every program under `corpus/m0/accepted/` runs on GnuCOBOL and on
  cobol-parity. Standard output and exit code must match byte for byte. A mismatch prints a hex
  dump and the command that repeats the comparison.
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

Run a program, compare it with GnuCOBOL, then run every test (on Windows, `.\gradlew`):

```sh
./gradlew -q :cli:run --args="run corpus/m0/accepted/hello.cbl"
./gradlew -q :cli:run --args="diff corpus/m0/accepted/hello.cbl"
./gradlew check
```

The first prints `HELLO, WORLD`, the second `identical: 13 bytes of standard output, exit code 0`.

Without GnuCOBOL, `./gradlew test -PskipOracle` runs the tests that do not need it.

## Roadmap

None of this exists yet. In the order planned:

1. Data items and `MOVE`
2. A seeded program generator and shrinker, so every failure replays from its seed
3. Arithmetic
4. Control flow
5. Files and `SORT`
6. A job layer: chains of steps with checkpoint and restart
7. Shadow run: a service that compares two systems side by side

## More

- [docs/architecture.md](docs/architecture.md): the modules and how they fit together
- [docs/semantics-notes.md](docs/semantics-notes.md): what GnuCOBOL turned out to do
- [docs/adr/](docs/adr): decisions and their reasons
- [CONTRIBUTING.md](CONTRIBUTING.md): ground rules and how to add a construct

## Licence

Licensed under the [Apache License 2.0](LICENSE).
