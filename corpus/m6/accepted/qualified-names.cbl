      * The same name in several groups. OF and IN name groups around
      * the item, each further out than the one in front of it.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-QUALIFIED-NAMES.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  R.
           05  G.
               10  A PIC X VALUE "1".
               10  B PIC 9 VALUE 2.
           05  H.
               10  A PIC X VALUE "3".
       01  S.
           05  A PIC X VALUE "4".
           05  FILLER.
               10  B PIC 9 VALUE 5.
       01  T.
           05  X PIC 9 VALUE 6.
       01  T2 REDEFINES T.
           05  X PIC X.
       PROCEDURE DIVISION.
           DISPLAY A OF G A IN H A OF S A IN G IN R A OF H OF R.
           DISPLAY B OF G B IN S.
           MOVE B OF S TO B IN G.
           ADD B OF R TO B OF S.
           DISPLAY G " " S.
           MOVE "7" TO X OF T2.
           ADD 1 TO X OF T.
           DISPLAY X IN T " " X IN T2.
           STOP RUN.
