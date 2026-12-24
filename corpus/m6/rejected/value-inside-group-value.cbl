      * A VALUE on a group and on an item inside it.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-VALUE-INSIDE-GROUP-VALUE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G VALUE "AB".
           05  A PIC X VALUE "C".
           05  B PIC X.
       PROCEDURE DIVISION.
           DISPLAY G.
           STOP RUN.
