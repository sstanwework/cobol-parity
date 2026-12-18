      * Digits that a narrow item has lost do not come back.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-CHAIN.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(5)V99 VALUE -12345.67.
       01  B PIC S9(3)V9.
       01  C PIC 9(5)V99.
       01  D PIC X(7).
       01  E PIC S9(5)V99.
       PROCEDURE DIVISION.
           MOVE A TO B.
           MOVE B TO C.
           MOVE B TO E.
           DISPLAY A " " B " " C " " E.
           MOVE "0012.3" TO D.
           MOVE D TO E.
           MOVE E TO B.
           DISPLAY D " " E " " B.
           STOP RUN.
