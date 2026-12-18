      * An item without a name is outside the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-UNNAMED.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  PIC X(3) VALUE "ABC".
       01  A PIC X.
       PROCEDURE DIVISION.
           DISPLAY A.
           STOP RUN.
