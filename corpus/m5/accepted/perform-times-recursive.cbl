      * The passes that are left belong to the statement. A PERFORM that
      * runs again inside of itself starts them anew, also for the one
      * around it.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-TIMES-RECURSIVE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  N PIC 9 VALUE 0.
       PROCEDURE DIVISION.
           PERFORM P-1.
           STOP RUN.
       P-1.
           ADD 1 TO N.
           DISPLAY "P-1 " N.
           IF N < 3 PERFORM P-1 2 TIMES.
           DISPLAY "END " N.
