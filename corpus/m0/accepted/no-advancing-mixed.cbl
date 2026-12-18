      * NO ADVANCING with and without WITH, between ordinary DISPLAYs.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M0-NO-ADVANCING-MIXED.
       PROCEDURE DIVISION.
           DISPLAY "A" WITH NO ADVANCING.
           DISPLAY "B" NO ADVANCING.
           DISPLAY "C".
           DISPLAY "D" "E" WITH NO ADVANCING
           DISPLAY "F" WITH NO
               ADVANCING
           DISPLAY "G".
           DISPLAY " " NO ADVANCING.
           DISPLAY "H".
           STOP RUN.
