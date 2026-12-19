      * The remainder has the sign of the dividend, because the
      * quotient is cut towards zero.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-REMAINDER-SIGNS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  P PIC S9(3) VALUE 17.
       01  N PIC S9(3) VALUE -17.
       01  F PIC S9(3) VALUE 5.
       01  G PIC S9(3) VALUE -5.
       01  Q PIC S9(3).
       01  R PIC S9(3).
       01  U PIC 9(3).
       PROCEDURE DIVISION.
           DIVIDE P BY F GIVING Q REMAINDER R.
           DISPLAY Q " " R.
           DIVIDE N BY F GIVING Q REMAINDER R.
           DISPLAY Q " " R.
           DIVIDE P BY G GIVING Q REMAINDER R.
           DISPLAY Q " " R.
           DIVIDE N BY G GIVING Q REMAINDER R.
           DISPLAY Q " " R.
           DIVIDE F INTO N GIVING U REMAINDER R.
           DISPLAY U " " R.
           DIVIDE F INTO N GIVING Q REMAINDER U.
           DISPLAY Q " " U.
           DIVIDE 7 BY 2 GIVING Q REMAINDER R.
           DISPLAY Q " " R.
           STOP RUN.
