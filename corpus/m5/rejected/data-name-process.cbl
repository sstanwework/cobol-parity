      * PROCESS is a directive for cobc, which skips the rest of the
      * line behind it. So it cannot name an item, although cobc does
      * not list it as a reserved word.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-DATA-NAME-PROCESS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  PROCESS PIC X VALUE "A".
       PROCEDURE DIVISION.
           DISPLAY PROCESS.
