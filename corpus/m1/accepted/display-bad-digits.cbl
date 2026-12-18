      * Bytes that are not digits are displayed as they are, but a
      * capital B is displayed as a space.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-DISPLAY-BAD-DIGITS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(5) VALUE "ABCDE".
       01  B PIC 9(5) VALUE "abcde".
       01  C PIC 9(5) VALUE "1 2 3".
       01  D PIC 9(5) VALUE "+-*/B".
       01  E PIC S9(5) VALUE "ABBA1".
       PROCEDURE DIVISION.
           DISPLAY "[" A "]".
           DISPLAY "[" B "]".
           DISPLAY "[" C "]".
           DISPLAY "[" D "]".
           DISPLAY "[" E "]".
           STOP RUN.
