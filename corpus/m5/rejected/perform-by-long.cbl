      * GnuCOBOL does not compile a step of more than 2147483647, also
      * when it has decimal places.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-BY-LONG.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  I PIC 9(12)V9.
       PROCEDURE DIVISION.
           PERFORM VARYING I FROM 1 BY 214748364.8 UNTIL I > 1
               DISPLAY I
           END-PERFORM.
