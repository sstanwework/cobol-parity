      * SPACE and ZERO in all their spellings.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-VALUE-FIGURATIVE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X(3) VALUE SPACE.
       01  B PIC X(3) VALUE SPACES.
       01  C PIC X(3) VALUE ZERO.
       01  D PIC X(3) VALUE ZEROS.
       01  E PIC X(3) VALUE IS zeroes.
       01  F PIC 9(3) VALUE ZERO.
       01  G PIC S9(3) VALUE ZEROS.
       01  H PIC S9V99 VALUE ZEROES.
       PROCEDURE DIVISION.
           DISPLAY "[" A "][" B "][" C "][" D "][" E "]".
           DISPLAY F " " G " " H.
           STOP RUN.
