      * GnuCOBOL compares two literals while it compiles.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-COMPARE-LITERALS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9 VALUE 5.
       PROCEDURE DIVISION.
           IF 5 = 5.0 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           STOP RUN.
