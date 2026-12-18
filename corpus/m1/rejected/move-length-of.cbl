      * LENGTH OF is outside the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-LENGTH-OF.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X(3).
       PROCEDURE DIVISION.
           MOVE LENGTH OF A TO A.
           DISPLAY A.
           STOP RUN.
