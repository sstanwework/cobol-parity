# Contributing

cobol-parity runs a declared subset of COBOL on the JVM, and its output must be
byte-identical to GnuCOBOL's. This page covers what you need, the commands, and the rules
every change follows. See [docs/architecture.md](docs/architecture.md) for how the modules
fit together.

## Prerequisites

- JDK 21. Gradle uses it to run the build and as the toolchain.
- GnuCOBOL from the Ubuntu 24.04 `gnucobol3` package, for the tests tagged `oracle`. On
  Windows it runs inside WSL 2. See [Installing the oracle](#installing-the-oracle).

You don't need Gradle or Scala installed: the wrapper and the build fetch them.

### Installing the oracle

On Windows, install the distribution once, then the package inside it:

```powershell
wsl --install -d Ubuntu-24.04
wsl -d Ubuntu-24.04 -u root -- apt update
wsl -d Ubuntu-24.04 -u root -- apt install -y gnucobol3
```

On Ubuntu 24.04:

```sh
sudo apt update
sudo apt install -y gnucobol3
```

The exact versions are pinned in `oracle/oracle.lock`. The oracle tests compare them with
what is installed and fail on a mismatch.

## Commands

On Windows, use `.\gradlew` in place of `./gradlew`.

- `./gradlew check` runs every test, including the tests tagged `oracle` (needs GnuCOBOL).
  If GnuCOBOL is missing, those tests fail; they never skip.
- `./gradlew test -PskipOracle` runs the fast tests only and does not need GnuCOBOL.
- `./gradlew :cli:run --args="run path/to/prog.cbl"` runs one program.
- `./gradlew :cli:run --args="diff path/to/prog.cbl"` compares one program with GnuCOBOL.
  Paths are relative to the repository root.
  Both stop a program that takes more than 100 million steps and return exit code 2, because it may
  never end. `--max-steps N` behind the file changes the limit.
  `diff` returns 2 as well when a run writes 32 MiB (33,554,432 bytes) of output, on either side.
- `./gradlew :cli:run --args="fuzz --start-seed 1 --count 1000"` compares the generated
  programs of a range of seeds with GnuCOBOL. It ends with exit code 1 if it finds something,
  and leaves a folder for each finding in `build/fuzz`. Here and in `replay` and `shrink`, a run
  that writes 32 MiB of output is stopped on either side, and that is a finding.
- `./gradlew :cli:run --args="replay --seed 42"` compares the program of one seed again.
- `./gradlew :cli:run --args="shrink --seed 42"` reduces a failing program to a small one.
- `./gradlew :cli:run --args="coverage --start-seed 1 --count 1000"` counts for each rule in the
  semantics notes how many generated programs exercise it. It does not need GnuCOBOL.

The last four also take `--size`, the largest number of statements in a program, and `--profile`:

- `rules`, the default, writes most statements around rules that are rare otherwise. The default size
  is 60.
- `realistic` draws every statement on its own, with no extra weight on rare rules. A program has
  paragraphs, and at least a third of the statements that its size allows. The default size is 300.

## Ground rules

1. **The oracle decides.** GnuCOBOL, at the version pinned in `oracle/oracle.lock` and
   with the flags in [ADR-0002](docs/adr/0002-oracle-native-package-and-wsl.md), is the
   specification. If you are unsure what COBOL does, don't rely on memory or a manual: write
   a small probe program, run it under the oracle, and match what you observe. Record
   anything surprising in `docs/semantics-notes.md`.
2. **Comparison is byte-exact.** The comparator never trims, never normalises line endings
   and never ignores whitespace. One differing byte fails the test. Read and write corpus
   files, record files and program output as bytes, never through line-ending or charset
   conversion.
3. **Runs are deterministic.** No wall-clock time, unseeded randomness, or iteration over
   unordered collections on any path that affects output. Every randomised test takes an
   explicit seed, prints it on failure, and prints the command that replays it.
4. **Unsupported means rejected.** A construct outside the supported subset fails at
   compile time with an `UnsupportedFeature` diagnostic naming the construct and source
   line. Never approximate silently. Update `docs/conformance.md` in the same commit that
   adds a feature.
5. **Never weaken a check to get green.** Don't delete, skip or loosen a test,
   special-case a seed or a program, or edit expected output by hand. If a test cannot
   pass, stop and say why in the issue or pull request.
6. **Only original material.** Every COBOL program in this repository is written here or
   produced by our generators. Never add COBOL, copybooks or data from an employer, a
   client or any other third-party source.

## Line endings and bytes

`.gitattributes` stores every text file with LF line endings, whatever your
`core.autocrlf` setting, and keeps `*.bat` and `*.cmd` as CRLF. Fixture types whose bytes
must never be rewritten, such as record files and archives, are marked `binary`. When you
introduce a new fixture extension, add it to that binary list in the same commit.

A corpus program is a text file with LF line endings. If a test needs source containing
CR, tabs or other control bytes, build those bytes in the test rather than committing
them.

## Adding a construct

Grow the subset one construct at a time:

1. **Probe.** Write small programs that exercise the construct and its edges, run them
   under the oracle, and note anything surprising in `docs/semantics-notes.md`.
2. **Add corpus programs.** Edge cases go under `corpus/<milestone>/accepted/`. Valid
   COBOL that is still outside the subset goes under `corpus/<milestone>/rejected/`, with
   its expected diagnostic listed in the rejection test. A program inside the subset whose
   run the engine stops on purpose, because GnuCOBOL has no defined result for it, goes under
   `corpus/<milestone>/stopped/`, with its diagnostic listed in `StoppedCorpusTest`.
3. **Implement** it in the front end and the engine, with unit tests.
4. **Update** `docs/conformance.md` in the same commit.
5. **Teach the generator** the construct, and give each new rule in the semantics notes an id
   and a check in the `coverage` package. See [below](#changing-the-generator).
6. **Run** the differential suite with `./gradlew check`, and a few thousand generated
   programs with `fuzz`.

## Generated programs

### Replaying a seed

A finding prints the command that repeats it, such as

```sh
./gradlew :cli:run --args="replay --seed 42"
```

A seed means a program only together with the generator version, the profile and the size, so the
report has all of them. The folder `build/fuzz/seed-42/` holds the program, the output and stored bytes of both
sides, and `report.txt` with a hex diff. For a finding from the nightly run, take the seed, and the
profile if it is `realistic`, from its log, and check out the commit it ran on.

### Shrinking it

```sh
./gradlew :cli:run --args="shrink --seed 42"
```

This takes about a minute. It writes `shrunk.cbl` and `shrunk.txt` into the same folder. The result
is in the subset and fails in the same way as the original. If a program on the way failed in
another way, it is there as `other-1.cbl`, and is worth a look of its own.

### From a failure to a corpus program

1. Find out which side is wrong. GnuCOBOL decides, so mostly it is ours. Probe around the shrunk
   program until you can say what the rule is.
2. Copy `shrunk.cbl` to `corpus/<milestone>/accepted/` under a name that says what it shows.
   Give it a comment line with the rule. If only the stored bytes differ, nothing else is needed:
   `StoredBytesTest` compares those for every corpus program.
3. Fix the runtime or the front end in the same commit, and write the rule into
   `docs/semantics-notes.md` with an id and the name of the corpus program.
4. If the form has no result worth matching, reject it instead: the program goes to
   `corpus/<milestone>/rejected/` with its diagnostic, and `docs/conformance.md` says so.
5. Replay the seed. It has to agree now.

A warning from the C compiler, or two GnuCOBOL builds that differ, mean that the result may depend
on what is in memory. Don't match such a result. Open an issue and decide there.

### Changing the generator

Any change to the programs it produces needs a new `ProgramGenerator.VERSION` in the same commit,
together with the new hashes in `ProgramGeneratorTest`. The test fails until both are done. A
refactoring must leave the hashes alone.

If a report still names the old version, class files are stale: run `.\gradlew :oracle:clean :cli:clean`.

Every rule has to stay covered by the 300 programs of the smoke test. This shows how many of them
exercise each rule:

```sh
./gradlew :cli:run --args="coverage --start-seed 1 --count 300 --size 150"
```

A new rule that fewer than 35 of them need is too rare, and the smoke test fails: write a passage
for it in `Passages`, `LoopPassages` or `ParagraphPassages`, or in `RecordPassages` if it needs
records of its own.

## Commits and dependencies

- One logical change per commit, with a [Conventional Commits](https://www.conventionalcommits.org/)
  message such as `feat(frontend): ...`, `fix(engine): ...` or `docs: ...`.
- Tests go in the same commit as the behaviour they cover.
- Pin every dependency version in `gradle/libs.versions.toml`. Add a dependency only when
  it earns its place, and say why in the commit message.
- Record any choice a future maintainer would question as an ADR in
  `docs/adr/NNNN-title.md`.
- Prefer plain, readable code over clever abstractions.
