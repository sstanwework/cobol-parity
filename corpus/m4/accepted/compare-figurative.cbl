      * ZERO is the number zero beside a number, and zeros in the
      * length of the item beside a text. SPACE is a text of spaces,
      * also beside a number.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-COMPARE-FIGURATIVE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3)   VALUE 0.
       01  B PIC S9V9   VALUE -0.
       01  C PIC X(3)   VALUE "000".
       01  D PIC X(3)   VALUE "0".
       01  E PIC X(3)   VALUE SPACE.
       01  F PIC 9(3)   VALUE "   ".
       PROCEDURE DIVISION.
           IF A = ZERO DISPLAY "ZERO" ELSE DISPLAY "NOT ZERO".
           IF B = ZEROS DISPLAY "ZERO" ELSE DISPLAY "NOT ZERO".
           IF C = ZEROES DISPLAY "ZERO" ELSE DISPLAY "NOT ZERO".
           IF D = ZERO DISPLAY "ZERO" ELSE DISPLAY "NOT ZERO".
           IF ZERO = C DISPLAY "ZERO" ELSE DISPLAY "NOT ZERO".
           IF E = SPACE DISPLAY "SPACE" ELSE DISPLAY "NOT SPACE".
           IF SPACES = E DISPLAY "SPACE" ELSE DISPLAY "NOT SPACE".
           IF C > SPACES DISPLAY "GREATER" ELSE DISPLAY "NOT GREATER".
           IF A = SPACES DISPLAY "SPACE" ELSE DISPLAY "NOT SPACE".
           IF F = SPACES DISPLAY "SPACE" ELSE DISPLAY "NOT SPACE".
           IF F = ZERO DISPLAY "ZERO" ELSE DISPLAY "NOT ZERO".
           STOP RUN.
