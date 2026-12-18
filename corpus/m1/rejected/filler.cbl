      * FILLER is outside the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-FILLER.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  FILLER PIC X(3) VALUE "ABC".
       01  A PIC X.
       PROCEDURE DIVISION.
           DISPLAY A.
           STOP RUN.
