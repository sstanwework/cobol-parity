      * With a ROUNDED quotient the remainder still belongs to the
      * quotient that is cut: 17 / 3 gives 6, and the remainder 2 of
      * the quotient 5.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-REMAINDER-ROUNDED.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(3) VALUE 17.
       01  Q PIC S9(3).
       01  R PIC S9(3).
       PROCEDURE DIVISION.
           DIVIDE A BY 3 GIVING Q REMAINDER R.
           DISPLAY Q " " R.
           DIVIDE A BY 3 GIVING Q ROUNDED REMAINDER R.
           DISPLAY Q " " R.
           DIVIDE A BY -3 GIVING Q ROUNDED REMAINDER R ROUNDED.
           DISPLAY Q " " R.
           STOP RUN.
