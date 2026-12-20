      * The subject is compared with an object as in an IF, with the
      * subject in front. An object can be an item, a literal, an
      * expression, SPACE or ZERO.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-EVALUATE-OBJECT.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3) VALUE 5.
       01  B PIC 9(2) VALUE 4.
       01  X PIC X(3) VALUE "AB".
       PROCEDURE DIVISION.
           EVALUATE A
               WHEN B DISPLAY "B"
               WHEN "5" DISPLAY "TEXT 5"
               WHEN "005" DISPLAY "TEXT 005"
               WHEN 5 DISPLAY "5"
           END-EVALUATE.
           EVALUATE A
               WHEN ZERO DISPLAY "ZERO"
               WHEN B * 2 - 3 DISPLAY "EXPRESSION"
               WHEN OTHER DISPLAY "OTHER"
           END-EVALUATE.
           EVALUATE X
               WHEN SPACE DISPLAY "SPACE"
               WHEN "ABC" DISPLAY "ABC"
               WHEN "AB" DISPLAY "AB"
           END-EVALUATE.
           EVALUATE A + B
               WHEN A DISPLAY "A"
               WHEN 9 DISPLAY "9"
           END-EVALUATE.
           EVALUATE 4
               WHEN A DISPLAY "A"
               WHEN B DISPLAY "B"
           END-EVALUATE.
           STOP RUN.
