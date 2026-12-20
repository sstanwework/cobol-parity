      * The first WHEN that matches wins, and no other one runs. If
      * there is none, WHEN OTHER runs, and without it nothing.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-EVALUATE-FIRST-MATCH.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9.
       PROCEDURE DIVISION.
           MOVE 2 TO A.
           EVALUATE A
               WHEN 1 DISPLAY "ONE"
               WHEN 2 DISPLAY "TWO"
               WHEN 2 DISPLAY "TWO AGAIN"
               WHEN OTHER DISPLAY "OTHER"
           END-EVALUATE.
           MOVE 3 TO A.
           EVALUATE A
               WHEN 1 DISPLAY "ONE"
               WHEN 2 DISPLAY "TWO"
               WHEN OTHER DISPLAY "OTHER"
           END-EVALUATE.
           EVALUATE A
               WHEN 1 DISPLAY "ONE"
               WHEN 2 DISPLAY "TWO"
           END-EVALUATE.
           EVALUATE A WHEN 1 DISPLAY "ONE" WHEN 3 DISPLAY "THREE".
           DISPLAY "END".
           STOP RUN.
