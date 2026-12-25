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
| `DATA DIVISION` with a `WORKING-STORAGE SECTION`; either can be empty or left out | Supported |
| `ENVIRONMENT DIVISION`, and every other section of the `DATA DIVISION` | Rejected |
| Sections and paragraphs, also empty ones, with statements in front of the first one | Supported |
| Names of up to 63 characters for them, also of digits only. A statement can qualify a paragraph with `OF` or `IN` and its section | Supported |
| Two paragraphs with the same name, if each statement that uses it can only mean one of them | Supported |
| Names that GnuCOBOL reserves for data items, and a few more, such as `CONSOLE` | Rejected, also where GnuCOBOL allows them |
| `INCLUDE` as the name of a paragraph, which GnuCOBOL allows, and `PROCESS`, whose line GnuCOBOL skips | Rejected |
| The name of a section for another section or a paragraph, and the name of a data item for either | Rejected, as GnuCOBOL does |
| Segment numbers, as in `S-1 SECTION 10` | Rejected, although GnuCOBOL allows them |
| `DECLARATIVES`, `END PROGRAM`, several programs in one file | Rejected |

## Data items

| Construct | Status |
|-----------|--------|
| Records at level 01 (or `1`) and 77: elementary items, and at level 01 group items | Supported |
| Items at levels 02 to 49, written with one or two digits, below a group item | Supported |
| A level that no item in front has, a level below an item at level 77, a group with a `PICTURE` clause, an item with neither a `PICTURE` clause nor items below it | Rejected, as GnuCOBOL does |
| Condition names (level 88) with `VALUE` or `VALUES`, lists, ranges with `THRU` or `THROUGH`, and a `FALSE` value, for elementary items and groups, also inside groups and tables | Supported |
| Levels 66 (`RENAMES`) and 78 (named constants) | Rejected |
| `FILLER` and items without a name at levels 02 to 49, also groups with named items below them | Supported |
| `FILLER` at level 01 or 77, an item without a name there, and a condition name for a `FILLER` item | Rejected, although GnuCOBOL allows the last |
| Data names of up to 63 characters that GnuCOBOL does not reserve | Supported |
| The same name for items in different groups, qualified with `OF` or `IN` and the groups around the item, from the nearest outward, so that the name fits one item or condition name only | Supported |
| A name that fits no item or more than one, also where one is a condition name | Rejected, as GnuCOBOL does |
| Two items or condition names with the same name and the same groups around them, `FILLER` not counted, which GnuCOBOL allows as long as the name is not used | Rejected |
| `PIC X`, `9`, `S9` with an optional `V`, symbol by symbol (`999`) or with counts (`9(3)`) | Supported |
| Numeric items of more than 38 digits | Rejected, as GnuCOBOL does |
| Alphabetic (`A`), scaled (`P`), edited and national pictures, and pictures that mix `X` and `9` | Rejected |
| `USAGE DISPLAY`, written out or not | Supported |
| Every other usage | Rejected |
| `VALUE` with an alphanumeric or numeric literal, `SPACE` or `ZERO`, for items of either category | Supported |
| `VALUE` with an alphanumeric literal, `SPACE` or `ZERO` for a group, and `VALUE` for an item in a table, which every element gets | Supported |
| `VALUE` pairings for an item that GnuCOBOL does not compile: `SPACE` for a numeric item, a sign for an unsigned item, a decimal point for an alphanumeric item | Rejected, as GnuCOBOL does |
| `VALUE` text of one repeated character that is longer than its item, such as `PIC X(2) VALUE "AAA"`, for which GnuCOBOL has no reliable result | Rejected |
| A numeric `VALUE` for a group, a text longer than the group, a `VALUE` for an item inside a group that has one | Rejected, although GnuCOBOL allows them |
| `VALUE` with another figurative constant or an `ALL` literal; `VALUES` for an item; `OR` between the values of a condition name | Rejected |
| `REDEFINES` directly behind the name, at every level: several of one item, and smaller than it. A larger one only at level 01 or 77. A `VALUE` inside a redefinition is ignored, as GnuCOBOL does | Supported |
| `REDEFINES` of an item at another level, of an item that redefines one, of one with items in between, or larger than its item inside a group | Rejected, as GnuCOBOL does |
| `REDEFINES` behind another clause, or of an item with `OCCURS` | Rejected, although GnuCOBOL allows them with a warning |
| `OCCURS n` and `OCCURS n TIMES` at levels 02 to 49, nested up to 16 deep, also in a redefinition | Supported |
| `OCCURS` nested deeper | Rejected, as GnuCOBOL does |
| `OCCURS` at level 01 or 77, and `OCCURS 0` | Rejected, although GnuCOBOL allows them |
| `OCCURS DEPENDING ON`, `INDEXED BY`, `ASCENDING KEY` and `DESCENDING KEY` | Rejected |
| `SIGN`, `JUSTIFIED`, `SYNCHRONIZED`, `BLANK WHEN ZERO`, `GLOBAL`, `EXTERNAL` | Rejected |
| A `WORKING-STORAGE SECTION` of more than 16 MiB, which GnuCOBOL allows | Rejected |

## Statements

| Construct | Status |
|-----------|--------|
| `DISPLAY` of one or more data items and literals, alphanumeric or numeric | Supported |
| `[WITH] NO ADVANCING` | Supported |
| `MOVE` of a data item, a literal, `SPACE` or `ZERO` to one or more data items, for every pairing of categories that GnuCOBOL compiles | Supported |
| `MOVE` to or from a group item, which copies the bytes as they are stored and fills up with spaces. A literal goes in as its digits, with its sign in front only if the group is at least 16 bytes longer than the digits | Supported |
| `MOVE` between items that share bytes, with text or groups on both sides, as if the sender were copied first | Supported |
| `MOVE` of an element of a table or a part to several receivers, which all get a copy of the sender taken before the first one | Supported |
| `MOVE` between items that share bytes, with a number on one side, where both places are known when the program is compiled | Rejected |
| `MOVE` of `SPACE` to a numeric item, of a number with decimal places to an alphanumeric item, or of a literal with decimal places to a group | Rejected, as GnuCOBOL does |
| `MOVE` of another figurative constant or an `ALL` literal, `MOVE CORRESPONDING`, special registers, functions | Rejected |
| `ADD ... TO`, `ADD ... GIVING`, `SUBTRACT ... FROM` and `SUBTRACT ... FROM ... GIVING`, with several operands and receivers | Supported |
| `MULTIPLY ... BY` and `DIVIDE ... INTO`, with several receivers | Supported |
| `MULTIPLY ... BY ... GIVING`, `DIVIDE ... INTO ... GIVING` and `DIVIDE ... BY ... GIVING`, with several receivers | Supported |
| `REMAINDER` after one quotient | Supported |
| `COMPUTE` with `+`, `-`, `*`, `/`, signs in front and parentheses, with or without spaces around them | Supported |
| `ROUNDED`, for each receiver on its own. Behind a remainder it has no effect, as in GnuCOBOL | Supported |
| `ON SIZE ERROR` and `NOT ON SIZE ERROR` with any supported statements inside, `END-ADD`, `END-SUBTRACT`, `END-MULTIPLY`, `END-DIVIDE`, `END-COMPUTE` | Supported |
| `IF ... [THEN] ... [ELSE ...] [END-IF]` with any supported statements inside, and `CONTINUE` | Supported |
| `EVALUATE` with one subject or several (`ALSO`), up to 31 of each and 31 nested statements, `WHEN OTHER` and `END-EVALUATE`. Subjects are values, conditions, `TRUE` and `FALSE` | Supported |
| Objects behind `WHEN`: values, ranges with `THRU` or `THROUGH`, both with `NOT` in front, `ANY`, conditions, `TRUE` and `FALSE`, where GnuCOBOL accepts them for the subject | Supported |
| `WHEN` with a part of a condition (`WHEN > 5`, `WHEN NUMERIC`), a range of conditions, a last `WHEN` without statements | Rejected, although GnuCOBOL allows them |
| `SET` of condition names `TO TRUE` and `TO FALSE` | Supported |
| `SET` of a condition name to a value that GnuCOBOL does not compile in a `MOVE` to its item, or to `FALSE` when it has no `FALSE` value | Rejected, as GnuCOBOL does |
| Every other `SET` | Rejected |
| `NEXT SENTENCE`, and an `IF` without statements in front of `ELSE` | Rejected, although GnuCOBOL allows both |
| `IF`, `EVALUATE`, inline `PERFORM` and `SIZE ERROR` phrases nested more than 100 deep, counted together, where an `ELSE IF` is one more level; parentheses nested more than 100 deep. GnuCOBOL allows both | Rejected |
| Expressions that need more than 31 intermediate results at once | Rejected, as GnuCOBOL does |
| `ROUNDED MODE`, `CORRESPONDING`, exponentiation (`**`), functions | Rejected |
| `EQUAL` in place of `=`, and a hyphen directly behind a name or number, as in `A- 1` | Rejected, although GnuCOBOL allows it |
| `ZERO` as an operand, which GnuCOBOL allows | Rejected |
| A calculation with an item of 20 or more digits that can hold a byte GnuCOBOL cannot read there, such as `-`, through `VALUE` or `MOVE` | Rejected |
| An operation on two literals that takes more than 18 digits, for which GnuCOBOL gives wrong results | Rejected |
| `PERFORM` of a paragraph or section, also `THRU` or `THROUGH` another one, and inline `PERFORM ... END-PERFORM` with any supported statements inside | Supported |
| Up to 254 `PERFORM`s that are open at the same time, also of the same paragraph. With one more the run stops with a diagnostic, because GnuCOBOL goes on in memory that it does not own | Supported |
| `TIMES` with a whole literal or an item without decimal places, zero and negative items included | Supported |
| A negative literal in front of `TIMES`, one above 9223372036854775807, `ZERO`, or an item with decimal places | Rejected, as GnuCOBOL does |
| `UNTIL` and `VARYING ... FROM ... BY ... UNTIL`, with `TEST BEFORE` or `TEST AFTER` and with up to three `AFTER`. The items are numeric, with or without decimal places | Supported |
| `BY` with a literal that is zero, or whose digits are above 2147483647 | Rejected, as GnuCOBOL does |
| `VARYING` without `BY`, more than three `AFTER`, `PERFORM UNTIL EXIT`, `PERFORM FOREVER`, an inline `PERFORM` without statements | Rejected, although GnuCOBOL allows them |
| `GO TO` a paragraph or section, and `GO TO ... DEPENDING ON` a numeric item. `TO` and `ON` can be left out | Supported |
| `GO TO` without a paragraph, and `ALTER` | Rejected |
| `EXIT`, `EXIT PARAGRAPH`, `EXIT SECTION`, and `EXIT PERFORM` with or without `CYCLE` in an inline `PERFORM` | Supported |
| `EXIT PROGRAM`, `GOBACK` | Rejected |
| `STOP RUN`, and running past the last statement | Supported |
| `DISPLAY` of figurative constants | Rejected |
| Items inside groups wherever an item can stand, and groups wherever GnuCOBOL takes one: in `DISPLAY`, `MOVE`, conditions and condition names | Supported |
| Qualified names (`OF`, `IN`) for items and condition names, in every statement and condition | Supported |
| A group where a number is expected: in a calculation, a comparison with an expression, as the count of `TIMES`, in `VARYING` and in `GO TO ... DEPENDING ON` | Rejected, as GnuCOBOL does |
| Subscripts behind an item in a table, one for each table around it, in every statement and condition: a whole literal, an item, an item with `+` or `-` and a whole literal, or an element of a table. An item counts as GnuCOBOL counts it, also with bytes that are not digits, an element on its own as if it had a sign, and a subscript past the `OCCURS` count reaches the bytes behind the element | Supported |
| Reference modification `(start:length)` and `(start:)` of an item, a group or an element of a table, in every statement and condition, with a start and a length of the same forms as a subscript. The part is text. A length of 0 takes no byte, except that a literal goes into an item of one byte as with length 1 | Supported |
| A condition name with the subscripts of its item | Supported |
| A subscript, start or length that reaches a byte outside its record, or that GnuCOBOL cannot count in 32 bits, a negative length, and a literal moved into a part longer than its item, when the program runs. The run stops with a diagnostic and exit code 2, because GnuCOBOL goes on in memory that it does not own | Supported |
| A literal subscript outside the `OCCURS` count, a literal start or length outside the item, a literal length of 0, the wrong number of subscripts, a text, a group or a part as a subscript, a part as the count of `TIMES`, in a calculation or of a condition name, a literal behind `+` or `-` above 2147483647, and a number with decimal places moved to a part | Rejected, as GnuCOBOL does |
| A space in front of the parenthesis, as in `T (2)`; other arithmetic in a subscript, start or length; an item with decimal places as a start or length; a numeric literal compared with a part whose length is an item; `=` or `NOT =` of a part with a literal start and a length from an item, with a text longer than the rest of the item | Rejected, although GnuCOBOL allows some |
| `INITIALIZE` of items, groups, elements of tables and parts: text gets spaces, numbers get zeros, and a group leaves out elementary `FILLER` items and redefinitions. A table gets copies of its first occurrence, `FILLER` bytes included | Supported |
| `INITIALIZE` with `WITH FILLER`, `ALL TO VALUE`, `THEN TO DEFAULT` or `REPLACING` | Rejected |
| `INITIALIZE` of a table without subscripts, or of a literal | Rejected, as GnuCOBOL does |
| `DISPLAY ... UPON`, `ON EXCEPTION`, `END-DISPLAY`, screen clauses | Rejected |
| `STOP RUN` with a return value, `STOP` with a literal | Rejected |
| Every other statement | Rejected |

## Conditions

| Construct | Status |
|-----------|--------|
| Comparisons with `=`, `<`, `>`, `<=`, `>=` and `<>`, and with `EQUAL TO`, `GREATER THAN`, `LESS THAN`, `GREATER THAN OR EQUAL TO` and `LESS THAN OR EQUAL TO`. `IS`, `TO` and `THAN` can be left out, `NOT` can stand in front | Supported |
| Comparing items and literals of either category, `SPACE` and `ZERO`, in every combination with at least one item | Supported |
| Expressions as in `COMPUTE`, compared with a number | Supported |
| `NUMERIC`, `ALPHABETIC`, `ALPHABETIC-LOWER` and `ALPHABETIC-UPPER`, with and without `NOT`, for an item | Supported |
| A group compared with an item, a literal, `SPACE` or `ZERO`, and in sign and class conditions: its bytes are compared as text, a number as its digits | Supported |
| `POSITIVE`, `NEGATIVE` and `ZERO`, with and without `NOT`, for an item or an expression | Supported |
| `AND`, `OR`, `NOT` and parentheses, also with the left side or the operator left out, as in `A = 1 OR 2` | Supported |
| Condition names, alone and among other conditions | Supported |
| An operator in front of `NOT`, as in `A = B AND > NOT C` | Rejected, although GnuCOBOL allows it |
| `A IS ZERO` as the first of several conditions, as in `A IS ZERO AND B = 7` | Rejected, as GnuCOBOL does |
| Comparing two literals, also if `cobc` makes one literal of several; an expression compared with a text | Rejected, although GnuCOBOL allows it |
| Class conditions for a literal, an expression or an item in parentheses; sign conditions for a literal | Rejected, although GnuCOBOL allows them |
| A numeric item compared with `-9223372036854775808` behind it, if the item has enough digits for that. The number can stand in front | Rejected, although GnuCOBOL allows it |
| `HIGH-VALUE`, `LOW-VALUE`, `QUOTE` and `ALL` literals; functions | Rejected |
| Comparing the number in an item of 20 or more digits that can hold a byte GnuCOBOL cannot read there | Rejected |
| Expressions that need more than 30 intermediate results on one side | Rejected, as GnuCOBOL does |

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
| Commas and semicolons between operands or clauses | Rejected |
| Tabs, CR, control characters, bytes above `0x7E` | Rejected |
| Debugging lines, `*>` comments, compiler directives, `COPY`, `REPLACE` | Rejected |
| Hexadecimal, national, boolean and null-terminated literals | Rejected |
