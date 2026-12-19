      * ON SIZE ERROR runs when a result has too many digits for its
      * receiver, and NOT ON SIZE ERROR when it fits. The word ON can
      * be left out, and the phrases can come in either order.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-SIZE-ERROR.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(2) VALUE 98.
       PROCEDURE DIVISION.
           ADD 1 TO A
               ON SIZE ERROR DISPLAY "TOO LARGE " A
               NOT ON SIZE ERROR DISPLAY "FITS " A
           END-ADD.
           ADD 1 TO A
               NOT SIZE ERROR DISPLAY "FITS " A
               SIZE ERROR DISPLAY "TOO LARGE " A
           END-ADD.
           ADD 1 TO A ON SIZE ERROR DISPLAY "TOO LARGE " A.
           ADD 1 TO A NOT ON SIZE ERROR DISPLAY "FITS " A.
           SUBTRACT 1 FROM A
               ON SIZE ERROR DISPLAY "TOO LARGE " A
               NOT ON SIZE ERROR DISPLAY "FITS " A.
           SUBTRACT 1 FROM -99 GIVING A
               ON SIZE ERROR DISPLAY "TOO LARGE " A
           END-SUBTRACT
           DISPLAY A.
           STOP RUN.
