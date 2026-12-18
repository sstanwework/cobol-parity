      * Two items with one name. GnuCOBOL compiles this as long as
      * no statement uses the name.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-DUPLICATE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  B PIC X.
       01  B PIC 9.
       01  A PIC X.
       PROCEDURE DIVISION.
           DISPLAY A.
           STOP RUN.
