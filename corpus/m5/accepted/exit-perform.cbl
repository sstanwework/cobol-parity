      * EXIT PERFORM goes on behind the innermost inline PERFORM. With
      * AFTER it leaves all levels.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-EXIT-PERFORM.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  I PIC 9.
       01  J PIC 9.
       PROCEDURE DIVISION.
           PERFORM 3 TIMES
               DISPLAY "ONE"
               EXIT PERFORM
               DISPLAY "NEVER"
           END-PERFORM
           PERFORM VARYING I FROM 1 BY 1 UNTIL I > 2
               PERFORM VARYING J FROM 1 BY 1 UNTIL J > 3
                   IF J = 2 EXIT PERFORM END-IF
                   DISPLAY "INNER " I J
               END-PERFORM
               DISPLAY "OUTER " I J
           END-PERFORM
           PERFORM VARYING I FROM 1 BY 1 UNTIL I > 3
               AFTER J FROM 1 BY 1 UNTIL J > 3
               IF I = 2 AND J = 2 EXIT PERFORM END-IF
               DISPLAY "BOTH " I J
           END-PERFORM
           DISPLAY "END " I J.
           PERFORM
               EXIT PERFORM
               DISPLAY "NEVER"
           END-PERFORM.
