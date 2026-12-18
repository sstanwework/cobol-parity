      * Commas between clauses are outside the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-COMMA.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X(3), VALUE "ABC".
       PROCEDURE DIVISION.
           DISPLAY A.
           STOP RUN.
