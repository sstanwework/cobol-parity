      * GnuCOBOL does not compile a count with decimal places.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-TIMES-DECIMALS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  N PIC 9V9 VALUE 2.5.
       PROCEDURE DIVISION.
           PERFORM N TIMES
               DISPLAY N
           END-PERFORM.
