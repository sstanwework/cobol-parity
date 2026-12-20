      * Inline PERFORMs, IFs and phrases can stand in each other. A
      * period may only follow the outermost END-PERFORM.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-INLINE-NESTED.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  I PIC 9.
       01  J PIC 9.
       01  N PIC 9 VALUE 7.
       PROCEDURE DIVISION.
           PERFORM VARYING I FROM 1 BY 1 UNTIL I > 2
               PERFORM VARYING J FROM 1 BY 1 UNTIL J > 2
                   IF I = J
                       DISPLAY "SAME " I
                   ELSE
                       PERFORM 2 TIMES
                           ADD 1 TO N
                               ON SIZE ERROR DISPLAY "FULL " N
                               NOT ON SIZE ERROR DISPLAY "N " N
                       END-PERFORM
               END-PERFORM
               PERFORM P-1
           END-PERFORM.
           STOP RUN.
       P-1.
           DISPLAY "P-1 " I J.
