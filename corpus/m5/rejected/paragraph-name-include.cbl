      * GnuCOBOL takes INCLUDE as the name of a paragraph, and PERFORM
      * INCLUDE runs it. With a word behind it, INCLUDE is a directive
      * that copies a file. The front end refuses the name, as it
      * refuses INCLUDE as a data name.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PARAGRAPH-NAME-INCLUDE.
       PROCEDURE DIVISION.
           PERFORM INCLUDE.
           DISPLAY "BACK".
           STOP RUN.
       INCLUDE.
           DISPLAY "IN INCLUDE".
