      * When the last byte of a signed item can be no digit, it counts
      * as zero. A space stays a space.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-DISPLAY-BAD-SIGN-BYTE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(3) VALUE "12A".
       01  B PIC S9(3) VALUE "12}".
       01  C PIC S9(3) VALUE "12z".
       01  D PIC S9(3) VALUE "12-".
       01  E PIC S9(3) VALUE "12 ".
       01  F PIC S9V99 VALUE "12A".
       01  G PIC S9V99 VALUE "12 ".
       PROCEDURE DIVISION.
           DISPLAY A B C D.
           DISPLAY "[" E "]".
           DISPLAY F.
           DISPLAY G.
           DISPLAY A B C D E F G.
           STOP RUN.
