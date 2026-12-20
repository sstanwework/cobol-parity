      * The start is a MOVE: digits that do not fit are lost, and so are
      * decimal places and the sign.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-VARYING-FROM.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  I PIC 9.
       01  K PIC 99V9.
       01  A PIC S999V99 VALUE -123.45.
       PROCEDURE DIVISION.
           PERFORM P-1 VARYING I FROM A BY 1 UNTIL I > 5.
           DISPLAY "BACK " I.
           PERFORM P-2 VARYING K FROM A BY 1 UNTIL K > 25.
           DISPLAY "BACK " K.
           PERFORM P-1 VARYING I FROM -1238.7 BY 1 UNTIL I = 0.
           DISPLAY "BACK " I.
           STOP RUN.
       P-1.
           DISPLAY "P-1 " I.
       P-2.
           DISPLAY "P-2 " K.
