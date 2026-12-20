      * A whole item is never equal to 5.5, so the compiler settles the
      * first IF and nothing reads A. Its last byte is still no digit
      * then. The program has to work out A < 5.5. That reads A, and
      * the last byte becomes 0.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-COMPARE-LITERAL-NOT-READ.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(3)  VALUE "12A".
       PROCEDURE DIVISION.
           IF A = 5.5 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A NUMERIC DISPLAY "NUMERIC" ELSE DISPLAY "NOT NUMERIC".
           IF A < 5.5 DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF A NUMERIC DISPLAY "NUMERIC" ELSE DISPLAY "NOT NUMERIC".
           STOP RUN.
