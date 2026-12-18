      * The last byte of a signed item holds its last digit and the
      * sign: p to y are the digits 0 to 9 of a negative number. In
      * an unsigned item they are only letters.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-DISPLAY-SIGN-BYTE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(3) VALUE "12p".
       01  B PIC S9(3) VALUE "12q".
       01  C PIC S9(3) VALUE "12r".
       01  D PIC S9(3) VALUE "12s".
       01  E PIC S9(3) VALUE "12t".
       01  F PIC S9(3) VALUE "12u".
       01  G PIC S9(3) VALUE "12v".
       01  H PIC S9(3) VALUE "12w".
       01  I PIC S9(3) VALUE "12x".
       01  J PIC S9(3) VALUE "12y".
       01  K PIC S9(3) VALUE "00p".
       01  L PIC 9(3) VALUE "12s".
       PROCEDURE DIVISION.
           DISPLAY A B C D E.
           DISPLAY F G H I J.
           DISPLAY K.
           DISPLAY L.
           STOP RUN.
