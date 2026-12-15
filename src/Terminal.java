import java.io.*;
import java.util.*;

class Terminal {
  static final Console console = System.console();
  static final Scanner in = new Scanner(System.in);

  static void print(String s) {
    System.out.println(s);
  }

  static String ask(String label) {
    System.out.print(label + " > ");
    System.out.flush();
    String s = console == null ? in.nextLine() : console.readLine();
    if (s == null) throw new NoSuchElementException();
    if (s.strip().equals("/back")) throw new IllegalArgumentException("Cancelled.");
    if (s.matches(".*\\p{Cntrl}.*")) throw new IllegalArgumentException("Unsupported characters.");
    return s.strip();
  }

  static String secret(String label) {
    if (console == null) return ask(label + " (visible input)");
    char[] a = console.readPassword("%s > ", label);
    if (a == null) throw new NoSuchElementException();
    String s = new String(a);
    Arrays.fill(a, ' ');
    return s;
  }

  static String required(String label, int max) {
    while (true) {
      String s = ask(label);
      if (!s.isBlank() && s.length() <= max) return s;
      print("Please enter 1 to " + max + " characters.");
    }
  }

  static int number(String label, int min, int max) {
    while (true) {
      try {
        int n = Integer.parseInt(ask(label));
        if (n >= min && n <= max) return n;
      } catch (NumberFormatException ignored) {
      }
      print("Enter a whole number from " + min + " to " + max + ".");
    }
  }

  static String choose(String label, String... options) {
    while (true) {
      String s = ask(label + " [" + String.join(" / ", options) + "]");
      for (String option : options) if (option.equalsIgnoreCase(s)) return option;
      print("Choose one of the listed values.");
    }
  }

  static boolean confirm(String label) {
    return choose(label, "yes", "no").equals("yes");
  }
}
