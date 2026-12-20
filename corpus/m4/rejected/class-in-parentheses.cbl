      * This compiles with GnuCOBOL, and the program crashes.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-CLASS-IN-PARENTHESES.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(4) VALUE 1.
       PROCEDURE DIVISION.
           IF (A) IS NUMERIC DISPLAY "NUMERIC".
           STOP RUN.
