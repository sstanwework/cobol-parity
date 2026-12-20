      * GnuCOBOL compiles this with a warning.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-WHEN-WITHOUT-STATEMENTS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9 VALUE 1.
       PROCEDURE DIVISION.
           EVALUATE A
               WHEN 1 DISPLAY "ONE"
               WHEN 2
           END-EVALUATE.
           STOP RUN.
