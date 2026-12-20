      * Reading the sign of an item puts a 0 in the place of a last
      * byte that can be no digit. A whole item on the left keeps that
      * byte when a whole item or a whole literal is on the right, but
      * the byte still counts as 0. A space always stays. It counts as
      * 0 on the left, and as -16 on the right.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-COMPARE-BAD-SIGN.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(3)   VALUE "12A".
       01  B PIC S9(3)   VALUE 120.
       PROCEDURE DIVISION.
           IF A = B DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A NUMERIC DISPLAY "REPAIRED" ELSE DISPLAY "AS BEFORE".
           IF A = 120 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A NUMERIC DISPLAY "REPAIRED" ELSE DISPLAY "AS BEFORE".
           IF B = A DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A NUMERIC DISPLAY "REPAIRED" ELSE DISPLAY "AS BEFORE".
           MOVE "12A" TO A.
           IF 120 = A DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A NUMERIC DISPLAY "REPAIRED" ELSE DISPLAY "AS BEFORE".
           MOVE "12A" TO A.
           IF A = 120.0 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A NUMERIC DISPLAY "REPAIRED" ELSE DISPLAY "AS BEFORE".
           MOVE "12A" TO A.
           IF A = "120" DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A NUMERIC DISPLAY "REPAIRED" ELSE DISPLAY "AS BEFORE".
           MOVE "12 " TO A.
           IF A = B DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF B = A DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A = A DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A NUMERIC DISPLAY "REPAIRED" ELSE DISPLAY "AS BEFORE".
           STOP RUN.
