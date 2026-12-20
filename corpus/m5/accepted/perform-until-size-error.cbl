      * A condition behind UNTIL ends in front of NOT SIZE ERROR, where
      * the other phrase of an ADD starts. Anywhere else in it, NOT is
      * a part of the condition.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-UNTIL-SIZE-ERROR.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9 VALUE 7.
       01  I PIC 9.
       01  J PIC 9.
       PROCEDURE DIVISION.
           MOVE 0 TO I.
           ADD 2 TO A
               SIZE ERROR PERFORM P-1 UNTIL I NOT < 2
               NOT SIZE ERROR DISPLAY "FITS " A
           END-ADD.
           ADD 2 TO A
               SIZE ERROR PERFORM P-1 UNTIL I NOT < 2
               NOT SIZE ERROR DISPLAY "FITS " A
           END-ADD.
           ADD 2 TO A
               ON SIZE ERROR
                   PERFORM P-1 VARYING I FROM 1 BY 1 UNTIL I > 1
                       AFTER J FROM 1 BY 1 UNTIL J > 2 OR NOT I < 3
               NOT
               ON SIZE ERROR DISPLAY "FITS " A.
           SUBTRACT 2 FROM A
               NOT SIZE ERROR PERFORM P-1 UNTIL I > 5
               SIZE ERROR DISPLAY "DOES NOT FIT"
           END-SUBTRACT.
           STOP RUN.
       P-1.
           ADD 1 TO I.
           DISPLAY "P-1 " I.
