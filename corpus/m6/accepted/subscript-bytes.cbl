      * How a subscript, a start and a length read bytes that are not
      * digits, and numbers that do not fit in 32 bits. A plain item
      * counts each byte as its distance from 0, so "1;" is 21. Behind
      * "+ 0", and as a length, an unsigned item of up to nine digits
      * counts such a byte as 0, so "1;" is 10 and " 3" is 3. Of a
      * number over 32 bits only the lower 32 bits count.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-SUBSCRIPT-BYTES.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G.
           05  T PIC 9(2) OCCURS 99.
       01  S PIC X(2).
       01  U REDEFINES S PIC 9(2).
       01  W PIC 9(10) VALUE 4294967298.
       01  K PIC 9(3).
       PROCEDURE DIVISION.
           PERFORM VARYING K FROM 1 BY 1 UNTIL K > 99
               MOVE K TO T(K)
           END-PERFORM.
           MOVE "1;" TO S.
           DISPLAY T(U) " " T(U + 0) " " G(U:2) " " G(1:U).
           MOVE " 3" TO S.
           DISPLAY T(U + 0) " " T(U + 2) " " G(U + 0:2) " " G(1:U).
           DISPLAY T(W) " " T(W + 0) " " G(W:2) " " G(1:W) " "
               G(W + 1:W + 0).
           STOP RUN.
