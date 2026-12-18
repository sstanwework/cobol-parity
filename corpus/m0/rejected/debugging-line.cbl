      * Debugging lines (D in column 7) are outside the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M0-DEBUGGING-LINE.
       PROCEDURE DIVISION.
           DISPLAY "ALWAYS".
      D    DISPLAY "ONLY WITH DEBUGGING MODE".
           STOP RUN.
