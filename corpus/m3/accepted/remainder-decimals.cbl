      * The remainder belongs to the quotient with the decimal places
      * of its receiver: 7 / 2 leaves 1 for PIC 9 and 0 for PIC 9V9.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-REMAINDER-DECIMALS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3)V99 VALUE 100.25.
       01  B PIC 9(3)V9  VALUE 7.5.
       01  Q PIC 9(3).
       01  V PIC 9(3)V99.
       01  R PIC 9(3)V9(5).
       01  S PIC 9(3).
       PROCEDURE DIVISION.
           DIVIDE 7 BY 2 GIVING Q REMAINDER R.
           DISPLAY Q " " R.
           DIVIDE 7 BY 2 GIVING V REMAINDER R.
           DISPLAY V " " R.
           DIVIDE A BY B GIVING Q REMAINDER R.
           DISPLAY Q " " R.
           DIVIDE A BY B GIVING V REMAINDER R.
           DISPLAY V " " R.
           DIVIDE A BY B GIVING Q REMAINDER S.
           DISPLAY Q " " S.
           STOP RUN.
