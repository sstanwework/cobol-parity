      * A statement with a SIZE ERROR phrase does not take the
      * shortcut for small whole numbers. So adding 0 stores a clean
      * number, spaces in front of a signed item are skipped, and
      * subtracting -2147483648 gives the right result.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-SIZE-ERROR-NO-SHORTCUT.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3)  VALUE "  4".
       01  B PIC 9(3)  VALUE "  4".
       01  C PIC S9(3) VALUE "  5".
       01  D PIC S9(4).
       01  E PIC S9(4).
       01  F PIC S9(12).
       PROCEDURE DIVISION.
           ADD 0 TO A.
           ADD 0 TO B ON SIZE ERROR DISPLAY "ERROR".
           DISPLAY "[" A "] [" B "]".
           ADD C TO D.
           ADD C TO E NOT ON SIZE ERROR DISPLAY "FITS".
           DISPLAY D " " E.
           SUBTRACT -2147483648 FROM F
               ON SIZE ERROR DISPLAY "ERROR"
           END-SUBTRACT.
           DISPLAY F.
           STOP RUN.
