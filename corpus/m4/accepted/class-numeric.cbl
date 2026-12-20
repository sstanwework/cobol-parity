      * NUMERIC is true when every character is a digit. The last digit
      * of a signed item can carry its sign. Spaces are not numeric.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-CLASS-NUMERIC.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3)   VALUE 12.
       01  B PIC 9(3)   VALUE " 12".
       01  C PIC S9(3)  VALUE -12.
       01  D PIC S9(3)  VALUE "1A".
       01  E PIC 9(3)   VALUE "12r".
       01  X PIC X(3)   VALUE "012".
       01  Y PIC X(3)   VALUE "12".
       01  Z PIC X(3)   VALUE "01r".
       01  W PIC 9V99   VALUE 1.25.
       PROCEDURE DIVISION.
           IF A IS NUMERIC DISPLAY "A" ELSE DISPLAY "NOT A".
           IF B IS NUMERIC DISPLAY "B" ELSE DISPLAY "NOT B".
           IF C IS NUMERIC DISPLAY "C" ELSE DISPLAY "NOT C".
           IF D IS NUMERIC DISPLAY "D" ELSE DISPLAY "NOT D".
           IF E IS NUMERIC DISPLAY "E" ELSE DISPLAY "NOT E".
           IF X IS NUMERIC DISPLAY "X" ELSE DISPLAY "NOT X".
           IF Y IS NOT NUMERIC DISPLAY "NOT Y" ELSE DISPLAY "Y".
           IF Z NOT NUMERIC DISPLAY "NOT Z" ELSE DISPLAY "Z".
           IF W NUMERIC DISPLAY "W" ELSE DISPLAY "NOT W".
           STOP RUN.
