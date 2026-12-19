      * An unsigned receiver gets a negative result without its sign.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-RESULT-TO-UNSIGNED.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3)   VALUE 5.
       01  B PIC 9(3)V9 VALUE 5.
       PROCEDURE DIVISION.
           SUBTRACT 12 FROM A B.
           DISPLAY A " " B.
           SUBTRACT 12 FROM A B.
           DISPLAY A " " B.
           ADD -20.55 B GIVING A B ROUNDED.
           DISPLAY A " " B.
           STOP RUN.
