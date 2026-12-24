      * A VALUE longer than its group is outside the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-GROUP-VALUE-TOO-LONG.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G VALUE "ABC".
           05  A PIC X(2).
       PROCEDURE DIVISION.
           DISPLAY G.
           STOP RUN.
