      * A byte that is not a digit counts as its distance from the
      * character 0, so a space counts as -16. For whole items of up to
      * 18 digits that is so for every byte. Otherwise spaces in front
      * do not count, and a number below zero wraps around in 64 bits.
      * Where a literal has decimal places, the second way is used as
      * well.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-COMPARE-BAD-BYTES.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3)    VALUE "  5".
       01  B PIC 9(4)    VALUE 5.
       01  C PIC 9(3)V9  VALUE 5.
       01  D PIC 9(2)    VALUE "-1".
       01  E PIC 9V9     VALUE 1.0.
       01  F PIC S9(3)   VALUE -5.
       01  G PIC 9(2)V9  VALUE 0.
       PROCEDURE DIVISION.
           IF A = B DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A < B DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF A = C DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A = 5 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A = 5.0 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF 5 = A DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF 5 > A DISPLAY "GREATER" ELSE DISPLAY "NOT GREATER".
           IF D < 1 DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF D < 1.0 DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF D < E DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF A > F DISPLAY "GREATER" ELSE DISPLAY "NOT GREATER".
           IF A < G DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           STOP RUN.
