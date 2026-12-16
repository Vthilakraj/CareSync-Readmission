import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.util.*;

/** One-time, local H2 -> MySQL copy. Do not call Store: it seeds empty databases. */
public final class TransferMySql {
  private static final String SOURCE =
      "jdbc:h2:./data/console;MODE=MySQL;DATABASE_TO_LOWER=TRUE;IFEXISTS=TRUE;ACCESS_MODE_DATA=r";

  private record Table(String name, String columns) {
    int count(Connection db) throws SQLException {
      try (Statement s = db.createStatement();
           ResultSet rows = s.executeQuery("SELECT COUNT(*) FROM " + name)) {
        rows.next();
        return rows.getInt(1);
      }
    }

    int copy(Connection source, Connection target) throws SQLException {
      int width = columns.split(",").length;
      String markers = String.join(",", Collections.nCopies(width, "?"));
      String insert = "INSERT INTO " + name + " (" + columns + ") VALUES (" + markers + ")";
      try (Statement read = source.createStatement();
           ResultSet rows = read.executeQuery("SELECT " + columns + " FROM " + name);
           PreparedStatement write = target.prepareStatement(insert)) {
        int copied = 0;
        while (rows.next()) {
          for (int i = 1; i <= width; i++) write.setObject(i, rows.getObject(i));
          write.addBatch();
          if (++copied % 250 == 0) write.executeBatch();
        }
        if (copied % 250 != 0) write.executeBatch();
        return copied;
      }
    }
  }

  private static final List<Table> TABLES = List.of(
      new Table("accounts", "username,full_name,email,digest,user_role,approved"),
      new Table("patients", "id,full_name,age,gender,phone,address,active"),
      new Table("encounters", "id,patient,discharge,features,probability,reviewer,remarks,due,completed,outcome")
  );

  public static void main(String[] args) {
    try {
      if (System.console() == null) throw new IllegalStateException("Open an interactive terminal.");
      System.out.println("CareSync transfer to local MySQL / careconsole");
      try (Connection source = DriverManager.getConnection(SOURCE, "sa", "")) {
        Map<Table,Integer> counts = new LinkedHashMap<>();
        for (Table t : TABLES) {
          counts.put(t, t.count(source));
          System.out.println("H2 " + t.name() + ": " + counts.get(t));
        }
        String port = System.console().readLine("MySQL port (Enter for 3306) > ").strip();
        if (port.isEmpty()) port = "3306";
        if (!port.matches("[0-9]{1,5}") || Integer.parseInt(port) < 1 || Integer.parseInt(port) > 65535)
          throw new IllegalArgumentException("Invalid port.");
        String user = System.console().readLine("MySQL username (same as Workbench) > ").strip();
        if (user.isEmpty()) throw new IllegalArgumentException("A MySQL username is required.");
        String url = "jdbc:mysql://localhost:" + port + "/careconsole?rewriteBatchedStatements=true";
        String password = MaskedInput.read("MySQL password", System.console());
        try (Connection target = DriverManager.getConnection(url, user, password)) {
          migrate(source, target, counts);
        }
        System.out.println("Transfer committed. Refresh Schemas in MySQL Workbench.");
        counts.forEach((table,n) -> System.out.println("MySQL " + table.name() + ": " + n));
      }
    } catch (Exception ex) {
      System.err.println("Transfer error: " + ex.getMessage());
      System.err.println("The source database was opened read-only. Check Workbench before retrying.");
      System.exit(1);
    }
  }

  private static void migrate(Connection source, Connection target, Map<Table,Integer> counts)
      throws Exception {
    // MySQL DDL commits implicitly. Only create missing tables before the data transaction.
    try (Statement s = target.createStatement()) {
      for (String sql : Files.readString(Path.of("schema.sql")).split(";")) {
        if (!sql.isBlank()) s.executeUpdate(sql.strip() + " ENGINE=InnoDB");
      }
      try (ResultSet rows = s.executeQuery(
          "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() "
          + "AND table_name IN ('accounts','patients','encounters') AND engine='InnoDB'")) {
        rows.next();
        if (rows.getInt(1) != TABLES.size())
          throw new SQLException("All destination tables must use InnoDB.");
      }
    }
    target.setAutoCommit(false);
    try {
      for (Table t : TABLES) {
        if (t.count(target) != 0)
          throw new SQLException("Destination " + t.name() + " already contains data. Copy cancelled.");
      }
      for (Table t : TABLES) {
        int copied = t.copy(source, target);
        if (copied != counts.get(t) || t.count(target) != copied)
          throw new SQLException("Row count mismatch in " + t.name());
      }
      target.commit();
    } catch (Exception error) {
      target.rollback();
      throw error;
    }
  }
}
