      * Exponentiation is not in the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-EXPONENTIATION.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3) VALUE 2.
       PROCEDURE DIVISION.
           COMPUTE A = A ** 3.
           DISPLAY A.
           STOP RUN.
