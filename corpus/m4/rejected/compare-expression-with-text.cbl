      * GnuCOBOL makes a number of the text in X, so this is true.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-COMPARE-EXPRESSION-WITH-TEXT.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3) VALUE 187.
       01  X PIC X(2) VALUE "AB".
       PROCEDURE DIVISION.
           IF A + 1 = X DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           STOP RUN.
