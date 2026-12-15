import java.net.URI;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.HexFormat;

// Download only the selected JDBC driver, verifying its pinned SHA-256 before use.
public class Drivers {
  public static void main(String[] args) throws Exception {
    boolean mysql = System.getenv().getOrDefault("CARE_URL", "").startsWith("jdbc:mysql:");
    String path =
        mysql
            ? "com/mysql/mysql-connector-j/9.7.0/mysql-connector-j-9.7.0.jar"
            : "com/h2database/h2/2.3.232/h2-2.3.232.jar";
    String expected =
        mysql
            ? "0353648eaa1c91e0f4020c959abf756bc866ffd583df22ae6b6f6e0cbd43eb44"
            : "8dae62d22db8982c3dcb3826edb9c727c5d302063a67eef7d63d82de401f07d3";
    Path dir = Files.createDirectories(Path.of("lib")),
        file = dir.resolve(Path.of(path).getFileName());
    if (check(file, expected)) return;
    System.out.println("Getting " + file.getFileName() + " from Maven Central...");
    Path temp = Files.createTempFile(dir, "driver", ".tmp");
    try (var in = URI.create("https://repo.maven.apache.org/maven2/" + path).toURL().openStream()) {
      Files.copy(in, temp, StandardCopyOption.REPLACE_EXISTING);
      if (!check(temp, expected)) throw new SecurityException("JDBC driver checksum mismatch");
      Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
    } finally {
      Files.deleteIfExists(temp);
    }
  }

  static boolean check(Path file, String hash) throws Exception {
    return Files.exists(file)
        && HexFormat.of()
            .formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)))
            .equals(hash);
  }
}
