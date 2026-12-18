      * Without STOP RUN, the run ends after the last statement,
      * with the last line still open.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M0-NO-STOP-RUN.
       PROCEDURE DIVISION.
           DISPLAY "FIRST".
           DISPLAY "LAST" WITH NO ADVANCING.
