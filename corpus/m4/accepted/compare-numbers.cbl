      * Two numbers are compared by their value, whatever their sizes
      * and decimal places are. A negative zero equals zero. VALUE -0
      * stores no sign, but a MOVE of -0.0 does.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-COMPARE-NUMBERS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3)    VALUE 5.
       01  B PIC 9       VALUE 5.
       01  C PIC S9(3)V99 VALUE 5.
       01  D PIC 9V9     VALUE 5.1.
       01  N PIC S9(3)   VALUE -5.
       01  M PIC S9V9    VALUE -5.5.
       01  Z PIC S9(2)   VALUE -0.
       01  L PIC 9(25)   VALUE 5.
       01  P PIC V99     VALUE .05.
       PROCEDURE DIVISION.
           IF A = B DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A = C DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A < D DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF N < B DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF M < N DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF L = C DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF L > D DISPLAY "GREATER" ELSE DISPLAY "NOT GREATER".
           IF P < B DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF Z = 0 DISPLAY "ZERO" ELSE DISPLAY "NOT ZERO".
           IF Z < 0 DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF A = 5.00 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF 5.5 > M DISPLAY "GREATER" ELSE DISPLAY "NOT GREATER".
           MOVE -0.0 TO Z.
           IF Z = 0 DISPLAY "ZERO" ELSE DISPLAY "NOT ZERO".
           IF Z < 0 DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           STOP RUN.
