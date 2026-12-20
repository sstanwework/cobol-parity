      * Statements up to END-PERFORM can stand in the place of a name,
      * in every form. Without a loop they run once.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-INLINE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  I PIC 9.
       01  J PIC 9.
       01  N PIC 9 VALUE 2.
       PROCEDURE DIVISION.
           PERFORM
               DISPLAY "ONCE"
               DISPLAY "ONCE"
           END-PERFORM
           PERFORM 2 TIMES DISPLAY "LITERAL" END-PERFORM
           PERFORM N TIMES DISPLAY "ITEM " N ADD 1 TO N END-PERFORM
           PERFORM UNTIL N = 2
               SUBTRACT 1 FROM N
               DISPLAY "UNTIL " N
           END-PERFORM
           PERFORM WITH TEST AFTER UNTIL N = 2
               DISPLAY "AFTER " N
           END-PERFORM.
           PERFORM VARYING I FROM 1 BY 1 UNTIL I > 2
               AFTER J FROM 1 BY 1 UNTIL J > 2
               DISPLAY "VARYING " I J
           END-PERFORM.
           DISPLAY "END " I J N.
