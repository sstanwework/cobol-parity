      * A group holds the bytes of the items below it, and DISPLAY
      * shows them as they are.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-GROUP-ITEM.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A.
           05  B PIC X VALUE "B".
           05  C PIC 9(3) VALUE 42.
           05  D.
               10  E PIC X(2).
               10  F PIC S9 VALUE -3.
       PROCEDURE DIVISION.
           DISPLAY "[" A "]".
           DISPLAY B C D.
           STOP RUN.
