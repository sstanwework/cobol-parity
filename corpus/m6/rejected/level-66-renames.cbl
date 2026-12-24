      * RENAMES is outside the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-LEVEL-66-RENAMES.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G.
           05  A PIC X VALUE "A".
           05  B PIC X VALUE "B".
       66  R RENAMES A THRU B.
       PROCEDURE DIVISION.
           DISPLAY R.
           STOP RUN.
