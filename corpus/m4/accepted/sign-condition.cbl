      * POSITIVE, NEGATIVE and ZERO compare with zero. A negative zero
      * is zero and neither of the other two. VALUE -0 stores no sign,
      * but a MOVE of -0.0 does.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-SIGN-CONDITION.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(3)  VALUE 5.
       01  B PIC S9V9   VALUE -0.1.
       01  C PIC S9(3)  VALUE -0.
       01  D PIC 9(3)   VALUE 0.
       01  E PIC X(3)   VALUE "000".
       01  F PIC X(3)   VALUE "0".
       PROCEDURE DIVISION.
           IF A IS POSITIVE DISPLAY "A+".
           IF A IS NEGATIVE DISPLAY "A-".
           IF A IS ZERO DISPLAY "A0".
           IF B POSITIVE DISPLAY "B+".
           IF B NEGATIVE DISPLAY "B-".
           IF B IS NOT ZERO DISPLAY "B NOT 0".
           IF C IS POSITIVE DISPLAY "C+".
           IF C IS NEGATIVE DISPLAY "C-".
           IF C IS ZERO DISPLAY "C0".
           IF D IS NOT POSITIVE DISPLAY "D NOT +".
           IF D NOT NEGATIVE DISPLAY "D NOT -".
           IF D ZERO DISPLAY "D0".
           IF E IS ZERO DISPLAY "E0".
           IF F IS ZERO DISPLAY "F0".
           IF F IS POSITIVE DISPLAY "F+".
           IF F IS NEGATIVE DISPLAY "F-".
           MOVE -0.0 TO C.
           IF C IS POSITIVE DISPLAY "C+".
           IF C IS NEGATIVE DISPLAY "C-".
           IF C IS ZERO DISPLAY "C0".
           STOP RUN.
