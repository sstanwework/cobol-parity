      * A group is compared as text, also with a number, and NUMERIC
      * asks whether all its bytes are digits.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-GROUP-COMPARE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G.
           05  GA PIC X(2) VALUE "12".
           05  GN PIC 9(3) VALUE 3.
       01  H.
           05  HN PIC S9(3) VALUE -45.
       01  N5 PIC 9(5) VALUE 12003.
       01  S5 PIC S9(5) VALUE -7.
       01  X5 PIC X(5) VALUE "12003".
       01  X7 PIC X(7) VALUE "1200300".
       01  F PIC 9(3)V99 VALUE 12.5.
       01  K.
           05  K3 PIC X(3) VALUE "-12".
       PROCEDURE DIVISION.
           IF G = "12003" DISPLAY "G = '12003'" END-IF.
           IF G = 12003 DISPLAY "G = 12003" END-IF.
           IF G = N5 DISPLAY "G = N5" END-IF.
           IF G = X5 DISPLAY "G = X5" END-IF.
           IF G < X7 DISPLAY "G < X7" END-IF.
           IF G NUMERIC DISPLAY "G NUMERIC" END-IF.
           IF H NUMERIC DISPLAY "H NUMERIC" END-IF.
           IF G = ZERO DISPLAY "G = ZERO" END-IF.
           IF H > G DISPLAY "H > G" END-IF.
           IF G = F DISPLAY "G = F" END-IF.
           IF S5 < G DISPLAY "S5 < G" END-IF.
           IF K = -12 DISPLAY "K = -12" END-IF.
           IF K = -125 DISPLAY "K = -125" END-IF.
           IF 12 < K DISPLAY "12 < K" END-IF.
           IF K = SPACE DISPLAY "K = SPACE" END-IF.
           MOVE ZERO TO G.
           IF G = ZERO DISPLAY "G = ZERO" END-IF.
           IF G = 0 DISPLAY "G = 0" END-IF.
           IF G ALPHABETIC DISPLAY "G ALPHABETIC" END-IF.
           MOVE SPACE TO G.
           IF G ALPHABETIC DISPLAY "G ALPHABETIC" END-IF.
           IF G = SPACE DISPLAY "G = SPACE" END-IF.
           STOP RUN.
