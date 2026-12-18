      * The ways to write a data description: levels 01, 1 and 77,
      * the clauses in any order, with and without IS, over several
      * lines, several on one line, and starting in area A or B.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-DESCRIPTION-FORMS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X(3) VALUE "aaa".
       1 B PICTURE X(3) VALUE IS "bbb".
       77  C PICTURE IS 9(3) VALUE 3.
       01  D VALUE "ddd" PIC IS X(3).
       01  E USAGE DISPLAY PIC X(3) VALUE "eee".
       01  F PIC X(3) USAGE IS DISPLAY VALUE "fff".
       01  G DISPLAY VALUE IS 7 PIC S9(3).
       01
         H
             PIC
             IS
               X(3)
         VALUE
       "hhh"
         .
       01  I PIC X VALUE "i". 01  J PIC X VALUE "j". 77 K PIC 9 VALUE 1.
           77  L PIC X VALUE "l" .
       01  m pic x(3) value "mmm".
       PROCEDURE DIVISION.
           DISPLAY A B C D.
           DISPLAY E F G H.
           DISPLAY I J K L M.
           STOP RUN.
