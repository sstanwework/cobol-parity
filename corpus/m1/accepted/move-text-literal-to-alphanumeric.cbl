      * Text literals in alphanumeric items.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-LITERAL-X.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  R1 PIC X.
       01  R2 PIC X(3).
       01  R3 PIC X(6).
       PROCEDURE DIVISION.
           MOVE "ABC" TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           MOVE "A" TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           MOVE " A " TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           MOVE "ABCDEFGH" TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           MOVE "" TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           MOVE '"' TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           MOVE "it's" TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           STOP RUN.
