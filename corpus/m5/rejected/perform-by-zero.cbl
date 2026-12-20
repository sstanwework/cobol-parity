      * GnuCOBOL does not compile this either.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-BY-ZERO.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  I PIC 9.
       PROCEDURE DIVISION.
           PERFORM VARYING I FROM 1 BY 0 UNTIL I = 1
               DISPLAY I
           END-PERFORM.
