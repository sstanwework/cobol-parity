      * Items that redefine another share its bytes, at level 01 and
      * inside a group, and an item can be redefined several times.
      * A VALUE in a redefinition is ignored.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-REDEFINES.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X(3) VALUE "123".
       01  B REDEFINES A PIC 9(3).
       01  C REDEFINES A PIC X(2) VALUE "ZZ".
       01  G.
           05  H PIC X(4) VALUE "1234".
           05  I REDEFINES H.
               10  I1 PIC X.
               10  I2 PIC 9(3).
           05  J REDEFINES H PIC X(2) VALUE "QQ".
           05  K PIC X VALUE "K".
       PROCEDURE DIVISION.
           DISPLAY A " " B " " C.
           ADD 1 TO B.
           DISPLAY A " " B " " C.
           MOVE "9" TO C.
           DISPLAY A.
           DISPLAY G " " I1 " " I2 " " J.
           ADD 5 TO I2.
           MOVE "AB" TO J.
           DISPLAY G " " H.
           STOP RUN.
