      * WORKING-STORAGE is the only section in the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-LOCAL-STORAGE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X(3) VALUE "ABC".
       LOCAL-STORAGE SECTION.
       01  B PIC X(3) VALUE "ABC".
       PROCEDURE DIVISION.
           DISPLAY A.
           STOP RUN.
