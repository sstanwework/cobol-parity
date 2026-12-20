      * Parentheses around the item leave the comparison with a long
      * number to the program. A number of up to 64 bits leaves the bad
      * last byte of the item as it is. A larger one is compared in
      * another way, and that makes a digit of the byte.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-COMPARE-LITERAL-64-BITS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(3) VALUE "12A".
       01  B PIC S9(3) VALUE "12A".
       PROCEDURE DIVISION.
           IF (A) < 9223372036854775807 DISPLAY "LESS".
           IF A NUMERIC DISPLAY "NUMERIC" ELSE DISPLAY "NOT NUMERIC".
           IF (B) < 9223372036854775808 DISPLAY "LESS".
           IF B NUMERIC DISPLAY "NUMERIC" ELSE DISPLAY "NOT NUMERIC".
           STOP RUN.
