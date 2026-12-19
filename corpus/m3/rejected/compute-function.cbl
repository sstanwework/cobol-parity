      * Intrinsic functions are not in the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-COMPUTE-FUNCTION.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(3) VALUE -2.
       PROCEDURE DIVISION.
           COMPUTE A = FUNCTION ABS(A) + 1.
           DISPLAY A.
           STOP RUN.
