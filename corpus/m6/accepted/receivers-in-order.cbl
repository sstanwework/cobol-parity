      * Each receiver is found after the one in front of it has been
      * stored, so MOVE TK(I) TO I TX(I) stores into the element that
      * the new I picks. With one operand and without GIVING, an
      * arithmetic statement reads the operand again for each receiver.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-RECEIVERS-IN-ORDER.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  TB.
           05  TE OCCURS 9.
               10  TK PIC 9.
               10  TX PIC X.
       01  I PIC 9.
       PROCEDURE DIVISION.
           MOVE "3A2B1C4D5E6F7G8H9I" TO TB. MOVE 1 TO I.
           MOVE TK(I) TO I TX(I).
           DISPLAY "MOVE  " TB " " I.
           MOVE "302010000000000000" TO TB. MOVE 1 TO I.
           ADD TK(I) TO I TK(I).
           DISPLAY "ADD1  " TB " " I.
           MOVE "302010000000000000" TO TB. MOVE 1 TO I.
           ADD TK(I) TK(2) TO I TK(I).
           DISPLAY "ADD2  " TB " " I.
           MOVE "302010000000000000" TO TB. MOVE 1 TO I.
           ADD TK(I) TO TK(2) GIVING I TK(I).
           DISPLAY "ADDG  " TB " " I.
           MOVE "302010000000000000" TO TB. MOVE 1 TO I.
           SUBTRACT TK(I) FROM I TK(I).
           DISPLAY "SUB   " TB " " I.
           MOVE "302010000000000000" TO TB. MOVE 1 TO I.
           MULTIPLY TK(I) BY I TK(I).
           DISPLAY "MUL   " TB " " I.
           MOVE "302010000000000000" TO TB. MOVE 1 TO I.
           MULTIPLY TK(I) BY TK(I) GIVING I TK(I).
           DISPLAY "MULG  " TB " " I.
           MOVE "302010000000000000" TO TB. MOVE 2 TO I.
           DIVIDE TK(I) INTO I TK(I).
           DISPLAY "DIV   " TB " " I.
           MOVE "302010000000000000" TO TB. MOVE 1 TO I.
           DIVIDE TK(I) INTO 7 GIVING I REMAINDER TK(I).
           DISPLAY "DIVR  " TB " " I.
           MOVE "302010000000000000" TO TB. MOVE 1 TO I.
           COMPUTE I TK(I) = TK(I) + 1.
           DISPLAY "COMP  " TB " " I.
           STOP RUN.
