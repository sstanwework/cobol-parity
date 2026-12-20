      * A SIZE ERROR phrase behind a statement in an IF belongs to that
      * statement. An IF in a phrase ends where the other phrase
      * starts, and a phrase in an IF ends at ELSE.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-IF-IN-SIZE-ERROR.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9 VALUE 8.
       01  B PIC 9 VALUE 1.
       PROCEDURE DIVISION.
           IF B = 1
               ADD 5 TO A ON SIZE ERROR DISPLAY "TOO LARGE"
           ELSE
               DISPLAY "NOT SHOWN"
           END-IF.
           DISPLAY A.
           ADD 1 TO A
               ON SIZE ERROR
                   IF B = 1 DISPLAY "ONE" ELSE DISPLAY "NOT ONE"
               NOT ON SIZE ERROR
                   IF B = 2 DISPLAY "TWO" ELSE DISPLAY "NOT TWO"
           END-ADD.
           DISPLAY A.
           ADD 1 TO A
               ON SIZE ERROR
                   IF B = 1 DISPLAY "ONE"
               NOT ON SIZE ERROR
                   DISPLAY "NO ERROR".
           DISPLAY A.
           STOP RUN.
