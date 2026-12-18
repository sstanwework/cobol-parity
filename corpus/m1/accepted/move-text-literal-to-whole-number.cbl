      * A text literal is not read as a number when the receiver has
      * no decimal places. Its characters are copied to the right
      * end of the item, with zeros in front.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-LITERAL-X-9.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  R1 PIC 9(2).
       01  R2 PIC 9(5).
       01  R3 PIC S9(2).
       01  R4 PIC S9(5).
       01  R5 PIC 9(5)V.
       01  R6 PIC 9(20).
       PROCEDURE DIVISION.
           MOVE "123" TO R1 R2 R3 R4 R5 R6.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]".
           MOVE "12" TO R1 R2 R3 R4 R5 R6.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]".
           MOVE "ABC" TO R1 R2 R3 R4 R5 R6.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]".
           MOVE "-12" TO R1 R2 R3 R4 R5 R6.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]".
           MOVE "+5" TO R1 R2 R3 R4 R5 R6.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]".
           MOVE "1.5" TO R1 R2 R3 R4 R5 R6.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]".
           MOVE " 12" TO R1 R2 R3 R4 R5 R6.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]".
           MOVE "12 " TO R1 R2 R3 R4 R5 R6.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]".
           MOVE "12A" TO R1 R2 R3 R4 R5 R6.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]".
           MOVE "1234567" TO R1 R2 R3 R4 R5 R6.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]".
           MOVE "p" TO R1 R2 R3 R4 R5 R6.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]".
           MOVE "12s" TO R1 R2 R3 R4 R5 R6.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]".
           STOP RUN.
