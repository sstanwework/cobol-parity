      * A text literal is read as a number when the receiver has
      * decimal places, as an item would be.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-LITERAL-X-V.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  R1 PIC 9(3)V99.
       01  R2 PIC S9(3)V99.
       01  R3 PIC V9.
       01  R4 PIC SV9.
       PROCEDURE DIVISION.
           MOVE "123" TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE "-12" TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE "1.5" TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE " 12" TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE "-1.55" TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE "1,234" TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE "ABC" TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE "12A" TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE "-" TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           STOP RUN.
