      * The same length written symbol by symbol, with a count,
      * or as a mix of both. Upper and lower case are the same.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-PICTURE-FORMS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  X1 PIC XXXXX VALUE "ab".
       01  X2 PIC X(5) VALUE "ab".
       01  X3 PIC XX(3)X VALUE "ab".
       01  X4 PIC x(00005) VALUE "ab".
       01  N1 PIC 99999 VALUE 42.
       01  N2 PIC 9(5) VALUE 42.
       01  N3 PIC 9(2)9(3) VALUE 42.
       01  N4 PIC 9(05) VALUE 42.
       01  S1 PIC S999 VALUE -42.
       01  S2 PIC s9(3) VALUE -42.
       01  D1 PIC 99V99 VALUE 4.25.
       01  D2 PIC 9(2)V9(2) VALUE 4.25.
       01  D3 PIC S9(2)v99 VALUE -4.25.
       PROCEDURE DIVISION.
           DISPLAY "[" X1 "][" X2 "][" X3 "][" X4 "]".
           DISPLAY N1 " " N2 " " N3 " " N4.
           DISPLAY S1 " " S2.
           DISPLAY D1 " " D2 " " D3.
           STOP RUN.
