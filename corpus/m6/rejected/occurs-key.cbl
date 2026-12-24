      * Keys of a table are outside the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-OCCURS-KEY.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G.
           05  T OCCURS 3 ASCENDING KEY IS K.
               10  K PIC 9.
       PROCEDURE DIVISION.
           DISPLAY G.
           STOP RUN.
