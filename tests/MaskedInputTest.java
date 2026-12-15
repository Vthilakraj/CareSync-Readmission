import java.io.*;
import java.util.NoSuchElementException;

/** Exercise the shared renderer with Windows and POSIX console key sequences. */
public class MaskedInputTest {
  public static void main(String[] args) throws IOException {
    check("abcd\r", "abcd", "****");
    check("\babc\bD\r", "abD", "***\b \b*");
    check("ab\177C\n", "aC", "**\b \b*");
    check("a b!\r", "a b!", "****");
    check("a\ud83d\ude01\b\r", "a", "**\b \b");
    check("\r", "", "");
    try {
      MaskedInput.collect("Test", () -> -1, new PrintWriter(new StringWriter()));
      throw new AssertionError("EOF should cancel");
    } catch (NoSuchElementException expected) {
    }
    System.out.println("Password mask checks passed.");
  }

  static void check(String input, String expected, String stars) throws IOException {
    StringWriter output = new StringWriter();
    StringReader keys = new StringReader(input);
    String result = MaskedInput.collect("Test", keys::read, new PrintWriter(output));
    if (!expected.equals(result)
        || !output.toString().equals("Test > " + stars + System.lineSeparator()))
      throw new AssertionError("Incorrect entry or mask");
  }
}
