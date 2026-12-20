      * GnuCOBOL compiles an IF without statements in front of ELSE and
      * warns. CONTINUE does the same without a warning.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-IF-WITHOUT-STATEMENTS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9 VALUE 5.
       PROCEDURE DIVISION.
           IF A = 5 ELSE DISPLAY "NOT SHOWN".
           STOP RUN.
