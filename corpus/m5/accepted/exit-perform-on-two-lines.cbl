      * EXIT and PERFORM belong together, also on two lines. So this is
      * one loop, and its first pass is the last one.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-EXIT-PERFORM-ON-TWO-LINES.
       PROCEDURE DIVISION.
           PERFORM 2 TIMES
               DISPLAY "ONE"
               EXIT
               PERFORM
               DISPLAY "NEVER"
           END-PERFORM.
           STOP RUN.
