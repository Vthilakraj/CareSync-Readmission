import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;

/** Read individual keys without echo. Only the mask goes to the terminal. */
final class MaskedInput {
  private MaskedInput() {}

  static String read(String label, Console console) {
    try {
      if (System.getProperty("os.name").startsWith("Windows")) return windows(label, console);
      return unix(label, console);
    } catch (InterruptedException stop) {
      Thread.currentThread().interrupt();
      throw new NoSuchElementException();
    } catch (IOException unavailable) {
      System.out.println("Star masking unavailable. Input will be hidden.");
      char[] hidden = console.readPassword("%s > ", label);
      if (hidden == null) throw new NoSuchElementException();
      try {
        return new String(hidden);
      } finally {
        Arrays.fill(hidden, '\0');
      }
    }
  }

  // Windows PowerShell is included with Windows. ReadKey(true) suppresses echo.
  // Key codes travel over a private pipe, never as arguments or temporary files.
  private static String windows(String label, Console console)
      throws IOException, InterruptedException {
    String exe =
        Path.of(
                System.getenv("SystemRoot"),
                "System32",
                "WindowsPowerShell",
                "v1.0",
                "powershell.exe")
            .toString();
    String script =
        "$ErrorActionPreference='Stop'; if ([Console]::IsInputRedirected) {exit 1}; "
            + "[Console]::WriteLine('READY'); [Console]::Out.Flush(); "
            + "do { $k=[Console]::ReadKey($true); $n=[int]$k.KeyChar; "
            + "[Console]::WriteLine($n); [Console]::Out.Flush() } while ($n -ne 13)";
    Process keys =
        new ProcessBuilder(exe, "-NoLogo", "-NoProfile", "-NonInteractive", "-Command", script)
            .redirectInput(ProcessBuilder.Redirect.INHERIT)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start();
    try (BufferedReader pipe = keys.inputReader(StandardCharsets.US_ASCII)) {
      if (!"READY".equals(pipe.readLine())) throw new IOException("No console");
      return collect(
          label,
          () -> {
            String line = pipe.readLine();
            if (line == null) throw new NoSuchElementException();
            return Integer.parseInt(line);
          },
          console.writer());
    } finally {
      keys.destroy();
    }
  }

  private static String stty(String... args) throws IOException, InterruptedException {
    List<String> cmd = new ArrayList<>();
    cmd.add("/bin/stty");
    cmd.addAll(Arrays.asList(args));
    Process p = new ProcessBuilder(cmd).redirectInput(ProcessBuilder.Redirect.INHERIT).start();
    String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.US_ASCII).strip();
    if (p.waitFor() != 0) throw new IOException("Unsupported terminal");
    return out;
  }

  private static String unix(String label, Console console)
      throws IOException, InterruptedException {
    String saved = stty("-g");
    Thread restore =
        new Thread(
            () -> {
              try {
                stty(saved);
              } catch (Exception ignored) {
              }
            });
    Runtime.getRuntime().addShutdownHook(restore);
    try {
      stty("-echo", "-icanon", "min", "1", "time", "0");
      return collect(label, console.reader()::read, console.writer());
    } finally {
      stty(saved);
      Runtime.getRuntime().removeShutdownHook(restore);
    }
  }

  interface Keys {
    int next() throws IOException;
  }

  static String collect(String label, Keys keys, PrintWriter out) throws IOException {
    StringBuilder value = new StringBuilder();
    out.print(label + " > ");
    out.flush();
    try {
      while (true) {
        int key = keys.next();
        if (key < 0 || key == 3 || key == 4) throw new NoSuchElementException();
        if (key == '\n' || key == '\r') return value.toString();
        if (key == 8 || key == 127) {
          if (value.length() > 0) {
            value.setLength(value.offsetByCodePoints(value.length(), -1));
            out.print("\b \b");
          }
        } else if (!Character.isISOControl(key)) {
          boolean pair =
              Character.isLowSurrogate((char) key)
                  && value.length() > 0
                  && Character.isHighSurrogate(value.charAt(value.length() - 1));
          value.append((char) key);
          if (!pair) out.print('*');
        }
        out.flush();
      }
    } finally {
      out.println();
      out.flush();
      for (int i = 0; i < value.length(); i++) value.setCharAt(i, '\0');
    }
  }
}
