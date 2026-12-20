      * A division by zero in a condition is no error. Its result is
      * larger than any number, or smaller if the dividend is negative.
      * It keeps the digits of the dividend, so two of them can be
      * compared as well. What is calculated from it has the digits of
      * the left side.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-COMPARE-DIVISION-BY-ZERO.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(3)  VALUE 1.
       01  B PIC S9(3)  VALUE 999.
       01  N PIC S9(3)  VALUE -1.
       01  Z PIC 9(3)   VALUE 0.
       01  D PIC 9V9    VALUE 1.5.
       01  F PIC 9(2)   VALUE 15.
       PROCEDURE DIVISION.
           IF A / Z > B DISPLAY "GREATER" ELSE DISPLAY "NOT".
           IF N / Z < B * -999 DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF A / Z = A / Z DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A / Z < B / Z DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF Z / Z = 0 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF D / Z = F / Z DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF F + A / Z = F / Z DISPLAY "EQUAL" ELSE DISPLAY "NOT".
           IF - (A / Z) = 0 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A / Z * 0 > B DISPLAY "GREATER" ELSE DISPLAY "NOT".
           IF A / Z IS POSITIVE DISPLAY "POSITIVE".
           STOP RUN.
