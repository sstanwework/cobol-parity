      * GnuCOBOL's compiler settles A > -1000, and the answer is no. It
      * does not see A behind parentheses, so the program compares the
      * numbers. Parentheses around a number change nothing. Around a
      * text of digits they do, and the program compares characters.
      * In EVALUATE they do not count at all.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-COMPARE-LITERAL-IN-PARENS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(3)  VALUE 205.
       PROCEDURE DIVISION.
           IF A > -1000 DISPLAY "GREATER" ELSE DISPLAY "NOT GREATER".
           IF (A) > -1000 DISPLAY "GREATER" ELSE DISPLAY "NOT GREATER".
           IF A > (-1000) DISPLAY "GREATER" ELSE DISPLAY "NOT GREATER".
           IF A < "1000" DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF (A) < "1000" DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF A < ("1000") DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF A < 1 OR ("1000") DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           EVALUATE (A)
               WHEN (1) THRU ("1000") DISPLAY "BETWEEN"
               WHEN OTHER DISPLAY "NOT BETWEEN"
           END-EVALUATE.
           STOP RUN.
