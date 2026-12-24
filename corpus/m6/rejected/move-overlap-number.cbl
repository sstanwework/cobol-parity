      * A MOVE between a number and an item that shares some of its
      * bytes. The result depends on how GnuCOBOL copies.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-MOVE-OVERLAP-NUMBER.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  R PIC X(8) VALUE "12345678".
       01  S REDEFINES R.
           05  FILLER PIC X.
           05  N PIC 9(5).
       PROCEDURE DIVISION.
           MOVE N TO R.
           DISPLAY R.
           STOP RUN.
