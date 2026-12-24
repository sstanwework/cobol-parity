# ADR-0002: The oracle is the Ubuntu GnuCOBOL package, through WSL on Windows

- Status: Accepted
- Date: 2026-12-19

## Context

GnuCOBOL defines what correct output is, so every developer machine and CI must run the
same build of it, with the same flags. Contributors work on Windows and Linux. CI runs on
GitHub's `ubuntu-24.04` runners.

The comparison is byte-exact, so nothing between the test and GnuCOBOL may rewrite bytes:
no line-ending conversion, no charset conversion, no shell quoting.

## Decision

### Where GnuCOBOL comes from

Use the `gnucobol3` package of Ubuntu 24.04. On Linux the harness runs commands directly. On
Windows it runs the same commands through `wsl.exe -d Ubuntu-24.04 --exec`.

`oracle/oracle.lock` pins three facts:

| Key                          | Read from |
|------------------------------|-----------|
| `ubuntu.version-id`          | `VERSION_ID` in `/etc/os-release` |
| `gnucobol3.package-version`  | `dpkg-query -W -f=${Version} gnucobol3` |
| `cobc.version-line`          | the first line of `cobc --version` |

The harness reads the live values before it runs anything and fails on a mismatch, naming
both values. If GnuCOBOL cannot be reached, oracle tests fail. They never skip.

The runtime library, `libcob`, produces the output and needs no fourth entry. `gnucobol3`
depends on `libcob4-dev` at its own exact version, which depends on `libcob4t64` at that
same exact version.

### How programs are compiled

```
cobc -x -std=default -fixed -o prog prog.cbl
```

Each flag was checked against `cobc --help` of the pinned version:

| Flag           | `cobc --help` says                              | Why it is here |
|----------------|-------------------------------------------------|----------------|
| `-x`           | build an executable program                     | The default, `-m`, builds a loadable module, which cannot be run on its own |
| `-std=default` | warnings/features for a specific dialect        | Names the dialect, so the reference does not depend on a default |
| `-fixed`       | use fixed source format (default)               | The subset is fixed-format. Named for the same reason |
| `-o <file>`    | place the output into \<file\>                  | Gives the executable a known name |

### Run-time checks stay off

`-debug` is left out of the flags. It makes the compiled program check its data while it runs.

Probes of the M1 subset with and without it found one difference. A `MOVE` from a numeric item whose
bytes are not a number stops the program with exit code 1, and GnuCOBOL writes the reason to standard
error:

```
libcob: prog.cbl:10: error: 'S' (Type: NUMERIC DISPLAY) not numeric: '1 2'
```

Without `-debug` the same `MOVE` goes through, and gives the same bytes every time. `DISPLAY` of such
an item and `MOVE` from alphanumeric to numeric are the same in both builds.

The reference runs without the checks because:

- `cobc` does not check unless asked to, so this is how a program behaves in a plain build.
- A stopped program has no further output to compare. Without the checks, the handling of bad data is
  itself compared, byte for byte.

Without checks, subscripts and reference modification can also reach outside an item. The flags stay
as they are, and [ADR-0008](0008-records-and-tables.md) settles this. While every byte lies in the same
record at level 01 or 77, GnuCOBOL's plain address arithmetic is matched. A reference with a byte
outside its record stops the run on our side, and so does a negative length. Such a run is a failure
and is never compared, because the result depends on what lies next to the record in memory.

### How files and environment are handled

- Source bytes go in through standard input to a file in a new directory under `/tmp`. Output
  comes back through standard output and standard error. No path under `/mnt` is used, so no
  Windows file system is involved.
- `--exec` skips the user's login shell. Arguments are limited to characters that no command
  line on the way can change.
- `wsl.exe` reports a command killed by signal 9 as exit code 9, where Linux reports 137. The
  Windows launcher therefore runs every command through a fixed `sh` wrapper that returns the
  Linux value, so both launchers agree.
- Every command, the version checks included, runs with a cleared environment:
  `PATH=/usr/bin:/bin` and `LC_ALL=C` only. A developer's locale, `COB_*` settings or a second
  GnuCOBOL under `/usr/local` cannot change the output.

## Consequences

- `apt upgrade` can replace the package on a developer machine. The lock check turns that into
  a clear failure instead of a different reference.
- If Ubuntu publishes a new build of the package, installing the pinned version in CI fails.
  Moving to the new version is a deliberate commit to the lock file, with the differential
  suite run against it.
- Windows contributors need WSL 2 with the `Ubuntu-24.04` distribution.
- Every command costs one `wsl.exe` start on Windows.

## Alternatives considered

- **A container image.** Rejected: on Windows it needs a container engine that itself runs on
  WSL 2, and it adds an image to build, pin and publish. The package is already one exact
  version from one archive on both sides, and the lock file verifies it.
- **Building GnuCOBOL from source.** Rejected: the result depends on the local compiler and
  libraries, which would then need pinning too.
- **A native Windows build of GnuCOBOL.** Rejected: it would be a different build from the one
  CI uses, with Windows line endings on standard output.
