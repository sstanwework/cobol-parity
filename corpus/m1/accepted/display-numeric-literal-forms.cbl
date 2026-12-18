      * A numeric literal is displayed as it is written: leading and
      * trailing zeros, the decimal point and the sign all stay.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-LITERAL-FORMS.
       PROCEDURE DIVISION.
           DISPLAY 007.
           DISPLAY 000.
           DISPLAY 1.50.
           DISPLAY 00.50.
           DISPLAY .5.
           DISPLAY 5.
           DISPLAY +5.
           DISPLAY -5.
           DISPLAY -.5.
           DISPLAY +01.50.
           DISPLAY 12345678901234567890123456789012345678.
           DISPLAY -1234567890123456789.0123456789012345678.
           STOP RUN.
