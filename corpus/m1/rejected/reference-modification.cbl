      * Reference modification is outside the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-REFERENCE-MODIFICATION.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X(3) VALUE "ABC".
       PROCEDURE DIVISION.
           DISPLAY A(1:2).
           STOP RUN.
