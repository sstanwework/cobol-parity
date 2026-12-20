      * The two literals on the right are one literal for GnuCOBOL.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-COMPARE-CONSTANTS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9 VALUE 5.
       PROCEDURE DIVISION.
           IF 5 = 2 + 3 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           STOP RUN.
