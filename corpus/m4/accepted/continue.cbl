      * CONTINUE does nothing. It can be the only statement where one
      * is needed.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-CONTINUE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9 VALUE 1.
       PROCEDURE DIVISION.
           CONTINUE.
           IF A = 1 CONTINUE ELSE DISPLAY "NOT SHOWN" END-IF.
           IF A = 2 DISPLAY "NOT SHOWN" ELSE CONTINUE.
           IF A = 1 CONTINUE DISPLAY "SHOWN" CONTINUE.
           ADD 9 TO A ON SIZE ERROR CONTINUE.
           DISPLAY A.
           STOP RUN.
