      * Statements after STOP RUN are compiled but never run,
      * in the same sentence or in later ones.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M0-AFTER-STOP-RUN.
       PROCEDURE DIVISION.
           DISPLAY "BEFORE" STOP RUN DISPLAY "SAME SENTENCE".
           DISPLAY "LATER SENTENCE".
           STOP RUN.
