      * SET can also give an item a value.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-SET-ITEM.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9.
       PROCEDURE DIVISION.
           SET A TO 5.
           DISPLAY A.
           STOP RUN.
