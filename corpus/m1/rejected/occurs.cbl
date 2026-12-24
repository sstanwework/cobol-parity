      * A table at level 01 is outside the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-OCCURS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X.
       01  B PIC X OCCURS 3 TIMES.
       PROCEDURE DIVISION.
           DISPLAY A.
           STOP RUN.
