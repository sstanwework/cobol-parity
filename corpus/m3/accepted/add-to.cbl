      * ADD changes each receiver by the operand, or by the sum of
      * several operands. Signs and decimal points are respected.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-ADD-TO.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  PRICE    PIC 9(3)V99 VALUE 19.99.
       01  DISCOUNT PIC S9(2)V9 VALUE -2.5.
       01  QUANTITY PIC 9(2)    VALUE 12.
       01  TOTAL    PIC S9(5)V99.
       01  ITEMS    PIC 9(4)    VALUE 88.
       PROCEDURE DIVISION.
           ADD PRICE TO TOTAL.
           DISPLAY TOTAL.
           ADD DISCOUNT TO TOTAL.
           DISPLAY TOTAL.
           ADD PRICE DISCOUNT 0.01 TO TOTAL.
           DISPLAY TOTAL.
           ADD QUANTITY TO ITEMS TOTAL.
           DISPLAY ITEMS " " TOTAL.
           ADD 1 TO ITEMS ADD -100 TO TOTAL.
           DISPLAY ITEMS " " TOTAL.
           STOP RUN.
