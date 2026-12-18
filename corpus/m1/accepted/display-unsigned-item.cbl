      * An unsigned item is displayed with every digit of its picture.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-DISPLAY-UNSIGNED.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(5) VALUE 42.
       01  B PIC 9(5) VALUE 0.
       01  C PIC 9 VALUE 7.
       PROCEDURE DIVISION.
           DISPLAY A.
           DISPLAY B.
           DISPLAY C.
           DISPLAY A B C.
           STOP RUN.
