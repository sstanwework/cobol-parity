      * An expression can stand on either side. Both sides are
      * calculated then, so an item on the other side is read as in
      * COMPUTE: spaces in front do not count, and a sign is repaired.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-COMPARE-EXPRESSION.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3)   VALUE 5.
       01  B PIC 9(3)   VALUE 3.
       01  C PIC 9(3)   VALUE "  8".
       01  D PIC S9(3)  VALUE "12A".
       01  E PIC 9V9    VALUE 1.6.
       PROCEDURE DIVISION.
           IF A + B = 8 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A * 2 > B * 3 DISPLAY "GREATER" ELSE DISPLAY "NOT".
           IF A - B = 2 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF B - A = -2 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A / B > E DISPLAY "GREATER" ELSE DISPLAY "NOT".
           IF (A + B) * 2 = 16.0 DISPLAY "EQUAL" ELSE DISPLAY "NOT".
           IF - A < B DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF C = 8 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF C = A + B DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF D = A * 24 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF D NUMERIC DISPLAY "NUMERIC" ELSE DISPLAY "NOT NUMERIC".
           IF A + B IS POSITIVE DISPLAY "POSITIVE".
           IF A - B * 2 IS NEGATIVE DISPLAY "NEGATIVE".
           IF A = 2 + 3 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A < 999 + 1 DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF 1 / 3 < E DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           STOP RUN.
