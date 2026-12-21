      * INCLUDE is a directive for cobc, which takes the word behind it
      * for a file to copy. So it cannot name an item, although cobc
      * does not list it as a reserved word.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-DATA-NAME-INCLUDE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  INCLUDE PIC X VALUE "A".
       PROCEDURE DIVISION.
           DISPLAY INCLUDE.
