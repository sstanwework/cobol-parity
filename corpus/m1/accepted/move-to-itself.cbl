      * The sender can be among the receivers. It keeps its bytes.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-TO-ITSELF.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X(3) VALUE "AB".
       01  N PIC 9(3) VALUE "1 2".
       01  S PIC S9(3) VALUE -45.
       01  T PIC S9(5).
       PROCEDURE DIVISION.
           MOVE A TO A.
           MOVE N TO N.
           MOVE S TO S.
           DISPLAY "[" A "][" N "][" S "]".
           MOVE S TO T S N.
           DISPLAY T S N.
           STOP RUN.
