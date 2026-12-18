      * The SIGN clause is outside the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-SIGN.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(3) SIGN IS LEADING SEPARATE.
       PROCEDURE DIVISION.
           DISPLAY A.
           STOP RUN.
