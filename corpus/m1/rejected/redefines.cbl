      * REDEFINES is outside the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-REDEFINES.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X(3).
       01  B REDEFINES A PIC 9(3).
       PROCEDURE DIVISION.
           DISPLAY A.
           STOP RUN.
