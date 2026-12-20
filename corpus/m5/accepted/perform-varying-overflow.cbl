      * The step is an ADD without SIZE ERROR. Digits in front of the
      * item are lost, and an unsigned item loses the sign.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-VARYING-OVERFLOW.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  N PIC 99 VALUE 0.
       01  I PIC 9.
       01  K PIC 99.
       01  L PIC S9.
       PROCEDURE DIVISION.
           PERFORM P-1 VARYING I FROM 7 BY 1 UNTIL N = 5.
           DISPLAY "BACK " I.
           MOVE 0 TO N.
           PERFORM P-1 VARYING I FROM 1 BY -1 UNTIL N = 4.
           DISPLAY "BACK " I.
           MOVE 0 TO N.
           PERFORM P-2 VARYING K FROM 98 BY 103 UNTIL N = 3.
           DISPLAY "BACK " K.
           MOVE 0 TO N.
           PERFORM P-3 VARYING L FROM -8 BY -1 UNTIL N = 4.
           DISPLAY "BACK " L.
           STOP RUN.
       P-1.
           ADD 1 TO N.
           DISPLAY "P-1 " I.
       P-2.
           ADD 1 TO N.
           DISPLAY "P-2 " K.
       P-3.
           ADD 1 TO N.
           DISPLAY "P-3 " L.
