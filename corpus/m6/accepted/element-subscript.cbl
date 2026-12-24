      * A table element on its own, as a subscript or a start, is read
      * as if it had a sign, also when it has none. A last byte that is
      * no digit, no digit with a minus sign and no space becomes 0, in
      * the element too, and the other bytes count as their distance
      * from 0. Behind + or - and as a length, the element is read as
      * any other item is.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-ELEMENT-SUBSCRIPT.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  R VALUE "ABCDEFGHIJKLMNOPQRST".
           05  H PIC X(10).
           05  C PIC X OCCURS 10.
       01  K.
           05  E PIC 9(2) OCCURS 3.
       PROCEDURE DIVISION.
           MOVE "1)0r0q" TO K.
           DISPLAY C(E(1)) C(E(2)) C(E(3)) " " K.
           MOVE "1:" TO K(1:2).
           DISPLAY R(E(1):2) " " K.
           MOVE "1;" TO K(1:2).
           DISPLAY C(E(1) + 0) " " R(1:E(1)) " " K.
           MOVE " 7" TO K(1:2).
           DISPLAY C(E(1) + 1) " " K.
           STOP RUN.
