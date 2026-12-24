      * Sign and class conditions for a group compare its bytes as
      * text: POSITIVE is greater than zeros, and Z = 0 compares with
      * a 0 and spaces.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-GROUP-CONDITIONS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G.
           05  GA PIC X(2) VALUE "12".
           05  GN PIC 9(3) VALUE 3.
       01  H.
           05  HN PIC S9(3) VALUE -45.
       01  Z.
           05  ZN PIC 9(3) VALUE 0.
       01  L.
           05  LA PIC X(3) VALUE "abc".
       PROCEDURE DIVISION.
           IF G POSITIVE DISPLAY "G POSITIVE" END-IF.
           IF G NEGATIVE DISPLAY "G NEGATIVE" END-IF.
           IF G ZERO DISPLAY "G ZERO" END-IF.
           IF H POSITIVE DISPLAY "H POSITIVE" END-IF.
           IF H NEGATIVE DISPLAY "H NEGATIVE" END-IF.
           IF Z ZERO DISPLAY "Z ZERO" END-IF.
           IF Z POSITIVE DISPLAY "Z POSITIVE" END-IF.
           IF NOT Z NEGATIVE DISPLAY "Z NOT NEGATIVE" END-IF.
           IF L ALPHABETIC-LOWER DISPLAY "L LOWER" END-IF.
           IF L NOT ALPHABETIC-UPPER DISPLAY "L NOT UPPER" END-IF.
           IF G > 0 DISPLAY "G > 0" END-IF.
           IF H < 0 DISPLAY "H < 0" END-IF.
           IF Z = 0 DISPLAY "Z = 0" END-IF.
           STOP RUN.
