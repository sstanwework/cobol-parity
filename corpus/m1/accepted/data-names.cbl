      * Data names: case does not matter, digits can come first,
      * hyphens can double up, 63 characters is the longest, and the
      * name can be the program's own or a word GnuCOBOL knows but
      * does not reserve.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-DATA-NAMES.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  Mixed-Case PIC X VALUE "a".
       01  1ST-ITEM PIC X VALUE "b".
       01  5E3 PIC X VALUE "c".
       01  1-2 PIC X VALUE "d".
       01  A--B PIC X VALUE "e".
       01  CONSOLE PIC X VALUE "f".
       01  S9 PIC X VALUE "g".
       01  M1-DATA-NAMES PIC X VALUE "h".
       01
       N23456789012345678901234567890123456789012345678901234567890123
           PIC X VALUE "i".
       01
       N2345678901234567890123456789012345678901234567890123456789012X
           PIC X VALUE "j".
       PROCEDURE DIVISION.
           DISPLAY MIXED-CASE mixed-case Mixed-Case.
           DISPLAY 1ST-ITEM 5E3 1-2 A--B.
           DISPLAY CONSOLE S9 M1-DATA-NAMES.
           DISPLAY
       N23456789012345678901234567890123456789012345678901234567890123
       N2345678901234567890123456789012345678901234567890123456789012X
           .
           STOP RUN.
