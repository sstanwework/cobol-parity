      * The last DISPLAY leaves its line open when the run stops.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M0-NO-ADVANCING-AT-END.
       PROCEDURE DIVISION.
           DISPLAY "FIRST LINE".
           DISPLAY "NO LINE ENDING FOLLOWS" WITH NO ADVANCING.
           STOP RUN.
