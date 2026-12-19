      * A division by zero changes nothing. With a SIZE ERROR phrase
      * it is a size error, for every receiver.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-DIVIDE-BY-ZERO.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(3) VALUE 5.
       01  B PIC 9(3)  VALUE " 1A".
       01  Z PIC S9    VALUE 0.
       PROCEDURE DIVISION.
           DIVIDE Z INTO A B.
           DISPLAY A " " B.
           DIVIDE A BY 0 GIVING B.
           DIVIDE 0 BY Z GIVING B.
           DISPLAY A " " B.
           DIVIDE Z INTO A B
               ON SIZE ERROR DISPLAY "SIZE ERROR"
               NOT ON SIZE ERROR DISPLAY "NONE"
           END-DIVIDE.
           DIVIDE A BY Z GIVING B REMAINDER A
               ON SIZE ERROR DISPLAY "SIZE ERROR"
           END-DIVIDE.
           DIVIDE Z BY A GIVING B
               ON SIZE ERROR DISPLAY "SIZE ERROR"
               NOT ON SIZE ERROR DISPLAY "NONE"
           END-DIVIDE.
           DISPLAY A " " B.
           STOP RUN.
