import java.nio.file.*;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

class Store {
  final Connection c;

  Store(Connection c) throws Exception {
    this.c = c;
    for (String sql : Files.readString(Path.of("schema.sql")).split(";"))
      if (!sql.isBlank()) update(sql);
    if (one("select count(*) from patients")[0].equals("0")) seed();
  }

  PreparedStatement statement(String sql, Object... args) throws SQLException {
    var s = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
    for (int i = 0; i < args.length; i++) s.setObject(i + 1, args[i]);
    return s;
  }

  int update(String sql, Object... args) throws SQLException {
    try (var s = statement(sql, args)) {
      return s.executeUpdate();
    }
  }

  int insert(String sql, Object... args) throws SQLException {
    try (var s = statement(sql, args)) {
      s.executeUpdate();
      try (var r = s.getGeneratedKeys()) {
        r.next();
        return r.getInt(1);
      }
    }
  }

  List<String[]> rows(String sql, Object... args) throws SQLException {
    var list = new ArrayList<String[]>();
    try (var s = statement(sql, args);
        var r = s.executeQuery()) {
      while (r.next()) {
        var row = new String[r.getMetaData().getColumnCount()];
        for (int i = 0; i < row.length; i++) row[i] = Objects.toString(r.getString(i + 1), "-");
        list.add(row);
      }
    }
    return list;
  }

  String[] one(String sql, Object... args) throws SQLException {
    var list = rows(sql, args);
    if (list.isEmpty()) throw new IllegalArgumentException("No matching record.");
    return list.get(0);
  }

  void seed() throws SQLException {
    System.out.println("Preparing 1,000 fictional records...");
    c.setAutoCommit(false);
    try {
      Random rand = new Random(296);
      try (var p =
              statement(
                  "insert into patients(id,full_name,age,gender,phone,address)"
                      + " values(?,?,?,?,?,?)");
          var e =
              statement(
                  "insert into encounters(patient,discharge,features,probability)"
                      + " values(?,?,?,?)")) {
        for (int i = 1; i <= 1000; i++) {
          int age = 20 + rand.nextInt(75);
          String gender = i % 2 == 0 ? "Male" : "Female";
          p.setInt(1, i);
          p.setString(2, (gender.equals("Male") ? "Arun" : "Meera") + " Demo " + i);
          p.setInt(3, age);
          p.setString(4, gender);
          p.setString(5, "-");
          p.setString(6, "Chennai");
          p.addBatch();
          String data =
              (1 + rand.nextInt(14))
                  + ","
                  + (i % 20 == 1 ? 12 : rand.nextInt(5))
                  + ","
                  + rand.nextInt(5)
                  + ","
                  + rand.nextInt(6)
                  + ","
                  + (1 + rand.nextInt(40))
                  + ","
                  + (1 + rand.nextInt(9))
                  + ","
                  + rand.nextInt(100)
                  + ","
                  + Logistic.choices[0][age / 10]
                  + ","
                  + gender;
          for (int j = 2; j < 7; j++) {
            var options = Logistic.choices[j];
            data += "," + options[rand.nextInt(options.length)];
          }
          e.setInt(1, i);
          e.setObject(2, LocalDate.now().minusDays(i % 90));
          e.setString(3, data);
          e.setDouble(4, Logistic.score(data));
          e.addBatch();
        }
        p.executeBatch();
        e.executeBatch();
      }
      c.commit();
    } catch (Exception x) {
      c.rollback();
      throw x;
    } finally {
      c.setAutoCommit(true);
    }
  }
}
