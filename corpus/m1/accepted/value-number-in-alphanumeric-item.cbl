      * A whole number as the VALUE of an alphanumeric item: its
      * digits start at the left, and the sign is dropped.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-VALUE-NUMBER-IN-TEXT.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X(5) VALUE 5.
       01  B PIC X(5) VALUE -5.
       01  C PIC X(5) VALUE +5.
       01  D PIC X(5) VALUE 007.
       01  E PIC X(5) VALUE 1234567.
       PROCEDURE DIVISION.
           DISPLAY "[" A "]".
           DISPLAY "[" B "]".
           DISPLAY "[" C "]".
           DISPLAY "[" D "]".
           DISPLAY "[" E "]".
           STOP RUN.
