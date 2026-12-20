      * The count is kept in 64 bits. A longer number turns into another
      * one: 18446744073709551618 is 2, and the one behind 2 to the 63rd
      * is negative.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-TIMES-LONG.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(20) VALUE 18446744073709551618.
       01  B PIC 9(19) VALUE 9223372036854775809.
       01  C PIC S9(20) VALUE -18446744073709551613.
       PROCEDURE DIVISION.
           DISPLAY "A".
           PERFORM P-1 A TIMES.
           DISPLAY "B".
           PERFORM P-1 B TIMES.
           DISPLAY "C".
           PERFORM P-1 C TIMES.
           STOP RUN.
       P-1.
           DISPLAY "P-1".
