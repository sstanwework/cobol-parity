      * ROUNDED behind the remainder compiles and does nothing: 2.75
      * is stored as 2.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-REMAINDER-NOT-ROUNDED.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(3)V99 VALUE 100.25.
       01  B PIC S9(3)V9  VALUE 7.5.
       01  Q PIC S9(3).
       01  R PIC S9(3).
       PROCEDURE DIVISION.
           DIVIDE A BY B GIVING Q REMAINDER R ROUNDED.
           DISPLAY Q " " R.
           DIVIDE B INTO -100.25 GIVING Q ROUNDED REMAINDER R ROUNDED.
           DISPLAY Q " " R.
           STOP RUN.
