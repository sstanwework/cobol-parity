      * GnuCOBOL compiles this as long as N is not used.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-CONDITION-NAME-TWICE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9 VALUE 5.
           88  N VALUE 5.
           88  N VALUE 6.
       PROCEDURE DIVISION.
           DISPLAY A.
           STOP RUN.
