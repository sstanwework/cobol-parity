      * When the quotient is too large for its receiver, the remainder
      * is stored all the same. It belongs to the whole quotient. The
      * remainder is stored last, also into the same item.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-REMAINDER-TOO-LARGE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(5) VALUE 12345.
       01  Q PIC 9(2) VALUE 55.
       01  R PIC 9(2) VALUE 66.
       01  S PIC 9(1) VALUE 7.
       PROCEDURE DIVISION.
           DIVIDE A BY 100 GIVING Q REMAINDER R
               ON SIZE ERROR DISPLAY "SIZE ERROR " Q " " R
           END-DIVIDE.
           DIVIDE A BY 500 GIVING Q REMAINDER S
               ON SIZE ERROR DISPLAY "SIZE ERROR " Q " " S
           END-DIVIDE.
           DIVIDE A BY 100 GIVING Q REMAINDER R.
           DISPLAY Q " " R.
           DIVIDE A BY 500 GIVING Q REMAINDER S.
           DISPLAY Q " " S.
           DIVIDE A BY 500 GIVING R REMAINDER R.
           DISPLAY R.
           DIVIDE A BY 7 GIVING A REMAINDER Q.
           DISPLAY A " " Q.
           STOP RUN.
