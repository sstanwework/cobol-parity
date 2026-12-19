      * Each receiver is judged on its own. The phrase runs once,
      * after the last receiver.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-SIZE-ERROR-SEVERAL.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(1) VALUE 5.
       01  B PIC 9(3) VALUE 5.
       01  C PIC 9(1) VALUE 5.
       01  D PIC 9(3) VALUE 5.
       PROCEDURE DIVISION.
           ADD 7 TO A B C D
               ON SIZE ERROR DISPLAY "E " A " " B " " C " " D
               NOT ON SIZE ERROR DISPLAY "N " A " " B " " C " " D
           END-ADD.
           ADD 7 TO B D
               ON SIZE ERROR DISPLAY "E " A " " B " " C " " D
               NOT ON SIZE ERROR DISPLAY "N " A " " B " " C " " D
           END-ADD.
           ADD B D GIVING D A C ROUNDED
               ON SIZE ERROR DISPLAY "E " A " " B " " C " " D
           END-ADD.
           STOP RUN.
