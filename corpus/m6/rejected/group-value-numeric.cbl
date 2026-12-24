      * A numeric VALUE on a group is outside the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-GROUP-VALUE-NUMERIC.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G VALUE 12.
           05  A PIC 9(2).
       PROCEDURE DIVISION.
           DISPLAY G.
           STOP RUN.
