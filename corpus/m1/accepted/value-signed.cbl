      * Signed items. The sign survives when digits are lost, and a
      * zero is positive.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-VALUE-SIGNED.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(5) VALUE 42.
       01  B PIC S9(5) VALUE +42.
       01  C PIC S9(5) VALUE -42.
       01  D PIC S9(5) VALUE -123450.
       01  E PIC S9(5) VALUE -1.5.
       01  F PIC S9(3)V99 VALUE -1.5.
       01  G PIC SV9 VALUE -.5.
       01  H PIC S9(5) VALUE -0.
       01  I PIC S9(3)V99 VALUE -0.
       01  J PIC S9(2) VALUE -100.
       01  K PIC SV9 VALUE -7.
       PROCEDURE DIVISION.
           DISPLAY A.
           DISPLAY B.
           DISPLAY C.
           DISPLAY D.
           DISPLAY E.
           DISPLAY F.
           DISPLAY G.
           DISPLAY H.
           DISPLAY I.
           DISPLAY J.
           DISPLAY K.
           STOP RUN.
