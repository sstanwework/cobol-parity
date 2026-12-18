      * After the decimal point only digits, plus, minus, comma,
      * slash and B are displayed as before it. Every other byte
      * becomes a zero.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-DISPLAY-BAD-FRACTION.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(2)V9(5) VALUE "AAABCDE".
       01  B PIC 9(2)V9(5) VALUE "+-+-,/B".
       01  C PIC 9(2)V9(5) VALUE "  1 2 3".
       01  D PIC 9(2)V9(5) VALUE "*.*.;:b".
       01  E PIC S9(2)V9(5) VALUE "1B2A3 p".
       PROCEDURE DIVISION.
           DISPLAY "[" A "]".
           DISPLAY "[" B "]".
           DISPLAY "[" C "]".
           DISPLAY "[" D "]".
           DISPLAY "[" E "]".
           STOP RUN.
