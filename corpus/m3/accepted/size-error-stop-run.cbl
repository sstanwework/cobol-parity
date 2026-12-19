      * STOP RUN inside a phrase ends the run.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-SIZE-ERROR-STOP-RUN.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9 VALUE 8.
       PROCEDURE DIVISION.
           ADD 1 TO A ON SIZE ERROR
               STOP RUN.
           DISPLAY A.
           ADD 1 TO A ON SIZE ERROR
               DISPLAY "LAST LINE"
               STOP RUN
               DISPLAY "NOT REACHED".
           DISPLAY "NOT REACHED".
           STOP RUN.
