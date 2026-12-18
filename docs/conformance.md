# Conformance

What cobol-parity accepts today. For every program inside this subset, standard output and exit
code must be byte-identical to GnuCOBOL's. Everything else is rejected at compile time with an
`UnsupportedFeature` diagnostic that names the construct and its source line.

## Program structure

| Construct | Status |
|-----------|--------|
| `IDENTIFICATION DIVISION.` and `PROGRAM-ID. name.` | Supported |
| Program names longer than 31 characters, or that clash with a name in C (`main`, `FILE`) | Rejected, as GnuCOBOL does |
| Program names such as `DISPLAY`, `SPACE` or `SECTION`, which the front end treats as reserved | Rejected, also where GnuCOBOL allows them |
| `PROCEDURE DIVISION.` with statements in sentences | Supported |
| `ENVIRONMENT DIVISION`, `DATA DIVISION` | Rejected |
| Sections, paragraphs, `END PROGRAM`, several programs in one file | Rejected |

## Statements

| Construct | Status |
|-----------|--------|
| `DISPLAY` of one or more alphanumeric or numeric literals | Supported |
| `[WITH] NO ADVANCING` | Supported |
| `STOP RUN`, and running past the last statement | Supported |
| `DISPLAY` of identifiers or figurative constants | Rejected |
| `DISPLAY ... UPON`, `ON EXCEPTION`, `END-DISPLAY`, screen clauses | Rejected |
| `STOP RUN` with a return value, `STOP` with a literal | Rejected |
| Every other statement | Rejected |

## Source text

| Construct | Status |
|-----------|--------|
| Fixed format: sequence area, indicator, program text in columns 8-72 | Supported |
| Comment lines (`*` and `/` in column 7), blank lines | Supported |
| Literals in quotation marks or apostrophes, with doubled delimiters | Supported |
| Literals continued with `-` in column 7 | Supported |
| Comment or blank lines inside a continued literal, continuing anything but an open literal | Rejected |
| Literals longer than 8191 characters | Rejected, as GnuCOBOL does |
| Empty literals (`""`), read as one space | Supported |
| Numeric literals such as `42`, `-5`, `+1.50` and `.5`, up to 38 digits | Supported |
| Numeric literals with more digits, with an exponent (`1.5E3`), or with no space before or after them | Rejected, although GnuCOBOL allows some |
| Printable ASCII source with LF line endings | Supported |
| Tabs, CR, control characters, bytes above `0x7E` | Rejected |
| Debugging lines, `*>` comments, compiler directives, `COPY`, `REPLACE` | Rejected |
| Hexadecimal, national, boolean and null-terminated literals | Rejected |
