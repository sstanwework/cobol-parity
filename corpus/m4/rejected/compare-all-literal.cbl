      * An ALL literal is repeated in the length of the item beside it.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-COMPARE-ALL-LITERAL.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  X PIC X(4) VALUE "ABAB".
       PROCEDURE DIVISION.
           IF X = ALL "AB" DISPLAY "EQUAL".
           STOP RUN.
