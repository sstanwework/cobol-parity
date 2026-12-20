      * Jumps out of an inline loop end it. When a PERFORM that is still
      * open ends later, its loop goes on.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-JUMPS-OUT-OF-LOOP.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  I PIC 9.
       01  N PIC 9 VALUE 0.
       PROCEDURE DIVISION.
           PERFORM VARYING I FROM 1 BY 1 UNTIL I > 5
               DISPLAY "I " I
               IF I = 2 GO TO P-1 END-IF
           END-PERFORM.
       P-1.
           DISPLAY "P-1 " I.
           PERFORM P-2 VARYING I FROM 1 BY 1 UNTIL I > 3.
           DISPLAY "BACK " I.
           STOP RUN.
       P-2.
           DISPLAY "P-2 " I.
           IF I = 2 AND N = 0 GO TO P-3.
       P-3.
           ADD 1 TO N.
           DISPLAY "P-3 " N.
           GO TO P-2.
