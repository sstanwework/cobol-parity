      * GnuCOBOL allows EQUAL in place of the equals sign.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-COMPUTE-EQUAL.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3) VALUE 2.
       PROCEDURE DIVISION.
           COMPUTE A EQUAL A * 3.
           DISPLAY A.
           STOP RUN.
