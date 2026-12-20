      * The compiler settles a comparison with a literal that has more
      * digits in front of the decimal point than the item. It does not
      * look at the sign, so nothing is greater than -1000. Zeros in
      * front do not count. A literal with more decimal places than the
      * item is never equal to it.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-COMPARE-LITERAL-TOO-LONG.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(3)   VALUE 5.
       01  B PIC 9(3)V9  VALUE 5.2.
       01  N PIC S9(3)   VALUE -999.
       PROCEDURE DIVISION.
           IF A > -1000 DISPLAY "GREATER" ELSE DISPLAY "NOT GREATER".
           IF A < -1000 DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF A < 1000 DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF -1000 < N DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF 1000 > N DISPLAY "GREATER" ELSE DISPLAY "NOT GREATER".
           IF A NOT = 1000 DISPLAY "NOT EQUAL" ELSE DISPLAY "EQUAL".
           IF A > -999 DISPLAY "GREATER" ELSE DISPLAY "NOT GREATER".
           IF A > -0999 DISPLAY "GREATER" ELSE DISPLAY "NOT GREATER".
           IF B = 5.25 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF B = 5.20 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF B < 5.25 DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF A = "0005" DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A > "1000" DISPLAY "GREATER" ELSE DISPLAY "NOT GREATER".
           IF A > "100A" DISPLAY "GREATER" ELSE DISPLAY "NOT GREATER".
           IF N > "1000" DISPLAY "GREATER" ELSE DISPLAY "NOT GREATER".
           STOP RUN.
