      * NOT beside an operator belongs to it, and so it counts for the
      * parts behind as well. Any other NOT is for one part only.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-CONDITION-ABBREVIATED-NOT.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9.
       PROCEDURE DIVISION.
           MOVE 5 TO A.
           IF A NOT = 5 OR 6 DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           IF NOT A = 5 OR 6 DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           IF A NOT = 6 AND 5 DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           IF A = 5 AND NOT 6 DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           IF A = 5 AND NOT = 6 DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           MOVE 6 TO A.
           IF NOT A = 5 OR 6 DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           IF NOT (A = 5 OR 6) DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           IF A NOT = 5 AND NOT 6 AND 7
               DISPLAY "TRUE"
           ELSE
               DISPLAY "FALSE".
           IF A NOT = 5 AND NOT 7 AND 8
               DISPLAY "TRUE"
           ELSE
               DISPLAY "FALSE".
           STOP RUN.
