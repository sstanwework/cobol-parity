      * A signed item whose last byte can be no digit gets a 0 there
      * when its sign is read. The group around it shows the change.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-STORED-SIGN-REPAIR.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G.
           05  S PIC S9(3) VALUE "12A".
       01  H.
           05  T PIC S9(3) VALUE "34B".
       01  U PIC S9(4).
       PROCEDURE DIVISION.
           DISPLAY G.
           DISPLAY S.
           DISPLAY G.
           DISPLAY H.
           MOVE T TO U.
           DISPLAY H " " U.
           STOP RUN.
