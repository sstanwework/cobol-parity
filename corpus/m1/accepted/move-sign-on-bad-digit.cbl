      * Cutting a negative number can leave a last byte that is not
      * a digit. The sign then turns it into another byte. DISPLAY
      * shows a zero either way, but the byte stays in R3.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-SIGN-BAD-DIGIT.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  S1 PIC S9(2)V9 VALUE "1As".
       01  S2 PIC S9(2)V9 VALUE "1 s".
       01  S3 PIC S9(2)V9 VALUE "1-s".
       01  S4 PIC S9(2)V9 VALUE "1.s".
       01  S5 PIC S9(2)V9 VALUE "1ps".
       01  S6 PIC S9(2)V9 VALUE "1!s".
       01  S7 PIC S9(2)V9 VALUE "1{s".
       01  R1 PIC S9(2).
       01  R2 PIC S9.
       01  R3 PIC S9.
       PROCEDURE DIVISION.
           MOVE S1 TO R1 R2.
           DISPLAY "[" R1 "]" "[" R2 "]".
           MOVE S2 TO R1 R2.
           DISPLAY "[" R1 "]" "[" R2 "]".
           MOVE S3 TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]".
           MOVE S4 TO R1 R2.
           DISPLAY "[" R1 "]" "[" R2 "]".
           MOVE S5 TO R1 R2.
           DISPLAY "[" R1 "]" "[" R2 "]".
           MOVE S6 TO R1 R2.
           DISPLAY "[" R1 "]" "[" R2 "]".
           MOVE S7 TO R1 R2.
           DISPLAY "[" R1 "]" "[" R2 "]".
           STOP RUN.
