      * GnuCOBOL reads "A- 1" as a subtraction. The front end reads a
      * word that ends in a hyphen, which is no name.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-COMPUTE-HYPHEN.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3) VALUE 2.
       PROCEDURE DIVISION.
           COMPUTE A = A- 1.
           DISPLAY A.
           STOP RUN.
