      * Intrinsic functions are outside the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-FUNCTION.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X(3).
       PROCEDURE DIVISION.
           MOVE FUNCTION LENGTH(A) TO A.
           DISPLAY A.
           STOP RUN.
