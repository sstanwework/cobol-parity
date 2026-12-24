      * FILLER at level 01 is outside the subset: nothing can use it.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-FILLER.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  FILLER PIC X(3) VALUE "ABC".
       01  A PIC X.
       PROCEDURE DIVISION.
           DISPLAY A.
           STOP RUN.
