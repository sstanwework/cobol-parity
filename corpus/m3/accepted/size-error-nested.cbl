      * A phrase or an END- word belongs to the last statement that
      * can still take it. Another statement in between ends the one
      * before it.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-SIZE-ERROR-NESTED.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9 VALUE 9.
       01  B PIC 9 VALUE 9.
       01  C PIC 9 VALUE 1.
       PROCEDURE DIVISION.
           ADD 1 TO A
               ON SIZE ERROR
                   ADD 1 TO B
                       ON SIZE ERROR DISPLAY "INNER"
                   END-ADD
                   DISPLAY "OUTER"
               NOT ON SIZE ERROR DISPLAY "NONE"
           END-ADD
           DISPLAY "AFTER 1".
           ADD 1 TO A ON SIZE ERROR
               ADD 1 TO C NOT ON SIZE ERROR DISPLAY "C IS " C.
           ADD 1 TO A ON SIZE ERROR
               ADD 1 TO C END-ADD NOT ON SIZE ERROR DISPLAY "NONE".
           ADD 1 TO A ON SIZE ERROR
               ADD 1 TO C DISPLAY "C IS " C
               NOT ON SIZE ERROR DISPLAY "NONE".
           ADD 1 TO A ON SIZE ERROR
               SUBTRACT 1 FROM C
           END-ADD
           DISPLAY "AFTER 2 " C.
           ADD 1 TO C ON SIZE ERROR
               SUBTRACT 1 FROM C
           END-SUBTRACT
               DISPLAY "SKIPPED".
           DISPLAY A B C.
           STOP RUN.
