package cobolparity.frontend

/**
 * Program names that GnuCOBOL refuses to compile. GnuCOBOL turns the program name into the name of
 * a C function, so a name can fail for reasons COBOL knows nothing about. The front end rejects
 * these names, because there is no reference output for a program that does not compile.
 *
 * docs/semantics-notes.md says how the lists were made.
 */
private[frontend] object ProgramNames:
  private val MaxLength = 31

  /** What is wrong with `name`, as the construct of a diagnostic, or None if it can be used. */
  def problem(name: String): Option[String] =
    if name.length > MaxLength then Some(s"program name longer than $MaxLength characters")
    else if cNames(name) then Some(s"program name $name, which clashes with a name in C")
    else None

  /** Spelling matters: `main` fails and `MAIN` does not. */
  private lazy val cNames: Set[String] = words(keywords) ++ words(libraryNames)

  private def words(list: String): Set[String] = list.split("\\s+").filter(_.nonEmpty).toSet

  /** Keywords of C and C++, which the GnuCOBOL compiler refuses by name. */
  private val keywords: String =
    """
      alignof asm auto bool break case catch char class const continue default delete do double
      else enum explicit extern false float for friend goto if inline int long mutable namespace
      new offsetof operator private protected public register restrict return short signed sizeof
      static struct switch template this throw true try typedef typeid typename typeof union
      unsigned using virtual void volatile while
    """

  /** Functions, types and macros of the C headers that GnuCOBOL's generated code includes. */
  private val libraryNames: String =
    """
      BUFSIZ DECLNORET EOF EXTFH EXTKEY FCD3 FILE KDB LDBINLE2 LDBINLE4 LDCOMPX2 LDCOMPX4 LSUCHAR
      STBINLE2 STBINLE4 STCOMPX2 STCOMPX4 argc argv asprintf bcmp bcopy bzero clearerr cobaddstrc
      cobcall cobcancel cobclear cobcols cobcommandline cobexit cobfunc cobgetch cobgetenv
      cobinit coblines coblongjmp cobmove cobprintf cobputenv cobrescanenv cobsavenv cobsavenv2
      cobsetjmp cobtidy colPtr ctermid dfSortPtr dprintf fclose fdopen feof ferror fflush ffs
      ffsl ffsll fgetc fgetpos fgets fileDef fileHandle fileno flockfile fmemopen fnamePtr fopen
      fopencookie fprintf fputc fputs fread freopen fscanf fseek fseeko fsetpos ftell ftello
      ftrylockfile funlockfile fwrite getc getchar getdelim getline getw idxNamePtr index kdbPtr
      likely linux longjmp main memccpy memchr memcmp memcpy memmem memmove mempcpy memset pclose
      perror popen printf putc putchar puts putw recPtr remove rename renameat rewind rindex
      scanf setbuf setbuffer setjmp setlinebuf setvbuf siglongjmp sigsetjmp snprintf sprintf
      sscanf stderr stdin stdout stpcpy stpncpy strcasecmp strcasestr strcat strchr strchrnul
      strcmp strcoll strcpy strcspn strdup strerror strlcat strlcpy strlen strncasecmp strncat
      strncmp strncpy strndup strnlen strpbrk strrchr strsep strsignal strspn strstr strtok
      strxfrm tempnam tmpfile tmpnam ungetc unix unlikely vasprintf vdprintf vfprintf vfscanf
      vprintf vscanf vsnprintf vsprintf vsscanf
    """
