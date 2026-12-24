      * A reference modification whose last byte lies behind the end
      * of the record. The run stops there.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-PART-PAST-RECORD.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  X PIC X(6) VALUE "ABCDEF".
       01  I PIC 9 VALUE 5.
       PROCEDURE DIVISION.
           DISPLAY X(I:2).
           ADD 1 TO I.
           DISPLAY X(I:2).
           STOP RUN.
