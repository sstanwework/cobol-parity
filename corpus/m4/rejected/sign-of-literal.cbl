      * A sign condition for a literal.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-SIGN-OF-LITERAL.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(4) VALUE 1.
       PROCEDURE DIVISION.
           IF 5 IS POSITIVE DISPLAY "POSITIVE".
           STOP RUN.
