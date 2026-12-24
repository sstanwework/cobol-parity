      * A table at level 77 is outside the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-OCCURS-LEVEL-77.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       77  T PIC X(2) OCCURS 3.
       01  A PIC X VALUE "A".
       PROCEDURE DIVISION.
           DISPLAY A.
           STOP RUN.
