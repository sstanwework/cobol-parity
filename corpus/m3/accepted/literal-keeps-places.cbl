      * GnuCOBOL gives a literal more decimal places when it adds it to
      * a number that has more, and never takes them away again. The
      * first division keeps 40 places and is rounded to 38. After the
      * ADD the same division keeps 38, and there is nothing to round.
      * A +3 is another literal, and so is a 3.0.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-LITERAL-KEEPS-PLACES.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9V99 VALUE 2.
       01  B PIC 9V9(4) VALUE 5.
       01  Z PIC 9 VALUE 0.
       01  N PIC S9(4)V9(4).
       01  F PIC SV9(38).
       PROCEDURE DIVISION.
           DIVIDE A BY 3 GIVING F ROUNDED.
           DISPLAY F.
           COMPUTE N = 3 + B.
           COMPUTE N = B * 3.
           COMPUTE N = B / Z + 3.
           ADD 3 TO B.
           DIVIDE A BY 3 GIVING F ROUNDED.
           DISPLAY F.
           ADD B 3 GIVING N.
           DIVIDE A BY 3 GIVING F ROUNDED.
           DISPLAY F.
           DIVIDE A BY +3 GIVING F ROUNDED.
           DISPLAY F.
           DIVIDE A BY 3.0 GIVING F ROUNDED.
           DISPLAY F.
      * The number can be negative, or a result of the compiler.
           DIVIDE A BY -7 GIVING F ROUNDED.
           DISPLAY F.
           SUBTRACT -7 FROM B GIVING N.
           DIVIDE A BY -7 GIVING F ROUNDED.
           DISPLAY F.
           DIVIDE A BY 12 GIVING F ROUNDED.
           DISPLAY F.
           COMPUTE N = B - (5 + 7).
           DIVIDE A BY 12 GIVING F ROUNDED.
           DISPLAY F.
      * It happens within a formula as well.
           COMPUTE F ROUNDED = (A + 21) / 21 - 1.
           DISPLAY F.
           STOP RUN.
