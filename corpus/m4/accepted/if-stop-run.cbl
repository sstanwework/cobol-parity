      * STOP RUN in a branch ends the run.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-IF-STOP-RUN.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9 VALUE 1.
       PROCEDURE DIVISION.
           IF A = 2
               STOP RUN
           END-IF.
           DISPLAY "STILL RUNNING".
           IF A = 1
               DISPLAY "LAST"
               STOP RUN
           ELSE
               DISPLAY "NOT SHOWN".
           DISPLAY "NOT SHOWN".
           STOP RUN.
