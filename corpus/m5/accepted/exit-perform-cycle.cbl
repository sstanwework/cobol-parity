      * EXIT PERFORM CYCLE skips the rest of a pass. The item steps and
      * the condition is tested as usual.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-EXIT-PERFORM-CYCLE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  I PIC 9.
       01  J PIC 9.
       PROCEDURE DIVISION.
           PERFORM VARYING I FROM 1 BY 1 UNTIL I > 4
               IF I = 2 EXIT PERFORM CYCLE END-IF
               DISPLAY "VARYING " I
           END-PERFORM
           PERFORM VARYING I FROM 1 BY 1 UNTIL I > 2
               AFTER J FROM 1 BY 1 UNTIL J > 3
               IF J = 2 EXIT PERFORM CYCLE END-IF
               DISPLAY "AFTER " I J
           END-PERFORM
           MOVE 0 TO I
           PERFORM 3 TIMES
               ADD 1 TO I
               IF I < 3 EXIT PERFORM CYCLE END-IF
               DISPLAY "TIMES " I
           END-PERFORM
           PERFORM TEST AFTER UNTIL I > 4
               ADD 1 TO I
               EXIT PERFORM CYCLE
               DISPLAY "NEVER"
           END-PERFORM
           DISPLAY "END " I.
           PERFORM
               DISPLAY "ONCE"
               EXIT PERFORM CYCLE
               DISPLAY "NEVER"
           END-PERFORM.
