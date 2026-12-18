      * Receivers are stored from left to right, each one from the
      * sender itself, not from the receiver before it.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-SEVERAL.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X(6) VALUE "12.34".
       01  B PIC 9(2).
       01  C PIC 9(3)V99.
       01  D PIC X(2).
       01  E PIC S9(4).
       PROCEDURE DIVISION.
           MOVE A TO B C D E.
           DISPLAY B " " C " " D " " E.
           MOVE 7 TO B C D E.
           DISPLAY B " " C " " D " " E.
           MOVE 8 TO B B.
           DISPLAY B.
           STOP RUN.
