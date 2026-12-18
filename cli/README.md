# cli

Command-line entry point.

```sh
./gradlew :cli:run --args="run corpus/m0/accepted/hello.cbl"
./gradlew :cli:run --args="diff corpus/m0/accepted/hello.cbl"
```

`run` executes a program and returns its exit code. `diff` also runs it on GnuCOBOL and compares
standard output and exit code byte for byte: 0 means identical, 1 different. Both return 2 when
they could not do their job, for example because the program is outside the subset.

Gradle adds lines of its own to standard output. To get exactly the program's bytes, use the
installed command:

```sh
./gradlew :cli:installDist
cli/build/install/cobol-parity/bin/cobol-parity run corpus/m0/accepted/hello.cbl
```

`replay --seed` will follow with the program generator.
