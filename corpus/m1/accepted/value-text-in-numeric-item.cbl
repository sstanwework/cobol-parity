      * Text as the VALUE of a numeric item is stored as it stands,
      * from the left, with spaces after it. It is not read as
      * a number.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-VALUE-TEXT-IN-NUMBER.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(5) VALUE "42".
       01  B PIC 9(5) VALUE "00042".
       01  C PIC 9(5) VALUE "1234567".
       01  D PIC S9(5) VALUE "-42".
       01  E PIC 9(3)V99 VALUE "1.5".
       01  F PIC 9(3) VALUE "".
       01  G PIC S9(3) VALUE "   ".
       PROCEDURE DIVISION.
           DISPLAY "[" A "]".
           DISPLAY "[" B "]".
           DISPLAY "[" C "]".
           DISPLAY "[" D "]".
           DISPLAY "[" E "]".
           DISPLAY "[" F "]".
           DISPLAY "[" G "]".
           STOP RUN.
