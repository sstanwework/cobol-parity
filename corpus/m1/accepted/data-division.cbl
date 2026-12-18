      * The smallest use of a data item: declare it, display it.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-DATA-DIVISION.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  GREETING PIC X(5) VALUE "HELLO".
       PROCEDURE DIVISION.
           DISPLAY GREETING.
           STOP RUN.
