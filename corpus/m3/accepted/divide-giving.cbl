      * DIVIDE A INTO B divides B by A, and DIVIDE A BY B divides A by
      * B.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-DIVIDE-GIVING.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(3) VALUE -20.
       01  B PIC S9(3) VALUE 3.
       01  C PIC S9(3)V99.
       01  D PIC S9(3).
       PROCEDURE DIVISION.
           DIVIDE A INTO B GIVING C D.
           DISPLAY C " " D.
           DIVIDE A BY B GIVING C D.
           DISPLAY C " " D.
           DIVIDE A BY B GIVING C ROUNDED D ROUNDED.
           DISPLAY C " " D.
           DIVIDE 2 INTO 7 GIVING C.
           DISPLAY C.
           DIVIDE 7 BY -2 GIVING D ROUNDED END-DIVIDE
           DISPLAY D.
           DISPLAY A " " B.
           STOP RUN.
