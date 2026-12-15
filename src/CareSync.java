import java.sql.*;
import java.time.*;
import java.util.*;

public class CareSync extends Terminal {
  final Store db;
  final Accounts auth;

  CareSync(Store db) {
    this.db = db;
    auth = new Accounts(db);
  }

  public static void main(String[] args) throws Exception {
    print(
        "\n"
            + "========================================================\n"
            + "   CARESYNC    |    Diabetes readmission    |    30 days\n"
            + "========================================================");
    print("Academic demo. Fictional records only. No clinical decisions.");
    String url =
        System.getenv()
            .getOrDefault("CARE_URL", "jdbc:h2:./data/console;MODE=MySQL;DATABASE_TO_LOWER=TRUE");
    boolean mysql = url.startsWith("jdbc:mysql:");
    print(mysql ? "Storage | MySQL" : "Storage | Local H2");
    String pass = System.getenv("CARE_PASSWORD");
    if (pass == null) pass = mysql ? secret("MySQL password") : "";
    try (Connection c =
        DriverManager.getConnection(
            url, System.getenv().getOrDefault("CARE_USER", mysql ? "careconsole" : "sa"), pass)) {
      new CareSync(new Store(c)).run();
    } catch (NoSuchElementException end) {
      print("Session ended.");
    } catch (SQLException ex) {
      System.err.println(
          "Database error "
              + ex.getSQLState()
              + ". Check driver, database, account and access. "
              + ex.getMessage());
      System.exit(1);
    }
  }

  void run() throws Exception {
    print("Type /back at a text prompt to cancel.");
    while (true)
      try {
        auth.setup();
        if (auth.user == null) {
          print("\n  1  Login       2  Sign up       3  Exit");
          switch (number("Choose", 0, 3)) {
            case 1 -> auth.login();
            case 2 -> auth.signup();
            default -> {
              return;
            }
          }
          continue;
        }
        boolean admin = auth.role.equals("ADMIN"), doctor = auth.role.equals("DOCTOR");
        print("\n---- " + auth.user + " / " + auth.role + " --------------------------------");
        print(
            " 1 Register patient    2 Browse patients    3 Search\n"
                + " 4 Update patient      5 Archive (admin)    6 Medical details\n"
                + " 7 Predict             8 Care guidance      9 Doctor review\n"
                + "10 Follow-up          11 Analytics         12 Logout\n"
                + "14 Record outcome     15 History            0 Exit");
        if (admin) print("13 Approve accounts");
        switch (number("Choose", 0, 15)) {
          case 0 -> {
            return;
          }
          case 1 -> edit(0);
          case 2 -> browse("");
          case 3 -> browse(required("Name or ID", 100));
          case 4 -> edit(patient());
          case 5 -> {
            if (admin) {
              int id = patient();
              if (confirm("Archive patient " + id + " and hide from active list?")) {
                db.update("update patients set active=false where id=?", id);
                print("Archived.");
              }
            } else print("Administrator only.");
          }
          case 6 -> encounter();
          case 7, 8 -> predict();
          case 9 -> {
            if (doctor) review();
            else print("Doctor only.");
          }
          case 10 -> follow();
          case 11 -> analytics();
          case 12 -> {
            auth.user = null;
            auth.role = null;
            print("Logged out.");
          }
          case 13 -> {
            if (admin) auth.approve();
            else print("Administrator only.");
          }
          case 14 -> outcome();
          case 15 -> history();
        }
      } catch (IllegalArgumentException | DateTimeException e) {
        print(e.getMessage());
      } catch (SQLException e) {
        if ("23505".equals(e.getSQLState()) || e.getErrorCode() == 1062)
          print("Username or email already registered.");
        else throw e;
      }
  }

  int patient() throws SQLException {
    int id = number("Patient ID", 1, Integer.MAX_VALUE);
    print(
        String.join(
            " | ",
            db.one(
                "select id,full_name,age,gender,phone,address from patients where active=true and"
                    + " id=?",
                id)));
    return id;
  }

  void edit(int id) throws SQLException {
    String name = required("Fictional full name", 100);
    int age = number("Age in years", 0, 99);
    String gender = choose("Recorded gender", Logistic.choices[1]);
    String phone = required("Phone or -", 20), address = required("Address or -", 150);
    if (!phone.matches("-|[+0-9 ()-]{7,20}")) throw new IllegalArgumentException("Invalid phone.");
    if (id == 0)
      id =
          db.insert(
              "insert into patients(full_name,age,gender,phone,address) values(?,?,?,?,?)",
              name,
              age,
              gender,
              phone,
              address);
    else
      db.update(
          "update patients set full_name=?,age=?,gender=?,phone=?,address=? where id=?",
          name,
          age,
          gender,
          phone,
          address,
          id);
    print("Saved patient ID " + id);
  }

  void browse(String term) throws SQLException {
    int id = term.matches("[0-9]{1,9}") ? Integer.parseInt(term) : -1;
    for (int offset = 0; ; offset += 20) {
      var rows =
          db.rows(
              "select id,full_name,age,gender,phone,address from patients where active=true and"
                  + " (id=? or lower(full_name) like ?) order by id limit 21 offset ?",
              id,
              "%" + term.toLowerCase(Locale.ROOT) + "%",
              offset);
      if (rows.isEmpty()) {
        print("No matches.");
        return;
      }
      print("ID | Name | Age | Gender | Phone | Address");
      for (var row : rows.subList(0, Math.min(20, rows.size()))) print(String.join(" | ", row));
      if (rows.size() < 21 || !confirm("Next page?")) return;
    }
  }

  void encounter() throws SQLException {
    int id = patient();
    if (confirm("New urgent symptoms?")) {
      print("Seek urgent medical help. Do not wait for a prediction.");
      return;
    }
    var p = db.one("select age,gender from patients where id=?", id);
    String day = ask("Discharge YYYY-MM-DD (Enter for today)");
    LocalDate date = day.isBlank() ? LocalDate.now() : LocalDate.parse(day);
    if (date.isAfter(LocalDate.now())) throw new IllegalArgumentException("Future discharge date.");
    StringJoiner data = new StringJoiner(",");
    String[] labels = {
      "Days in hospital",
      "Prior inpatient visits",
      "Emergency visits",
      "Outpatient visits",
      "Medications",
      "Diagnoses",
      "Lab procedures"
    };
    int[] max = {14, 21, 76, 42, 81, 16, 132};
    for (int i = 0; i < 7; i++)
      data.add("" + number(labels[i], i == 0 || i == 4 || i == 5 ? 1 : 0, max[i]));
    data.add(Logistic.choices[0][Integer.parseInt(p[0]) / 10]).add(p[1]);
    String[] categories = {
      "HbA1c", "Glucose", "Insulin", "Medication change", "Diabetes medication"
    };
    for (int i = 0; i < 5; i++) data.add(choose(categories[i], Logistic.choices[i + 2]));
    int key =
        db.insert(
            "insert into encounters(patient,discharge,features) values(?,?,?)",
            id,
            date,
            data.toString());
    print("Saved encounter " + key + ". Choose 7 and use patient ID " + id + ".");
  }

  String[] latest() throws SQLException {
    return db.one(
        "select id,features,discharge,probability,reviewer,remarks,due,outcome from encounters"
            + " where patient=? order by discharge desc,id desc limit 1",
        patient());
  }

  void predict() throws SQLException {
    var e = latest();
    double p = Logistic.score(e[1]);
    db.update("update encounters set probability=? where id=?", p, e[0]);
    System.out.printf(
        Locale.ROOT,
        "Encounter %s | %s | Logistic regression%n30-day risk %.2f%% | %s | Prediction %s (demo"
            + " cutoff 50%%)%n",
        e[0],
        e[2],
        100 * p,
        Logistic.band(p),
        p >= .5 ? "YES" : "NO");
    print("Academic estimate only. A low score cannot rule out readmission.");
    var x = e[1].split(",");
    print("Care guidance | Review discharge instructions and follow-up with your care team.");
    if (Integer.parseInt(x[1]) + Integer.parseInt(x[2]) > 0)
      print("* Discuss prior hospital visits and barriers to follow-up.");
    if (Integer.parseInt(x[4]) >= 10 || x[12].equals("Ch"))
      print("* Bring an updated medication list to your pharmacist.");
    if (x[9].startsWith(">") || x[10].startsWith(">"))
      print("* Ask your clinician about glucose results and monitoring goals.");
    if (!x[11].equals("No"))
      print("* Review insulin safety and signs of low blood sugar with your clinician.");
    if (p >= .3) print("* Flag for a clinician to review follow-up needs.");
    print("Do not change treatment based on this score.");
  }

  void review() throws SQLException {
    var e = latest();
    if (e[3].equals("-")) {
      print("Run prediction first.");
      return;
    }
    print(
        "Latest encounter "
            + e[0]
            + " | "
            + e[2]
            + " | "
            + Logistic.band(Double.parseDouble(e[3]))
            + " | Previous remarks "
            + e[5]);
    String notes = required("Review notes", 250);
    db.update("update encounters set reviewer=?,remarks=? where id=?", auth.user, notes, e[0]);
    print("Review saved.");
  }

  void follow() throws SQLException {
    var tasks =
        db.rows(
            "select e.id,p.id,p.full_name,e.due from encounters e join patients p on e.patient=p.id"
                + " where p.active=true and e.completed=false and e.due is not null order by e.due"
                + " limit 20");
    print("Upcoming | Encounter / Patient / Name / Date");
    for (var row : tasks) print(String.join(" | ", row));
    int n = number("1 Schedule latest encounter   2 Complete by encounter ID   0 Back", 0, 2);
    if (n == 1) {
      var e = latest();
      LocalDate d = LocalDate.parse(ask("Follow-up YYYY-MM-DD"));
      if (d.isBefore(LocalDate.now())) throw new IllegalArgumentException("Choose today or later.");
      db.update("update encounters set due=?,completed=false where id=?", d, e[0]);
      print("Scheduled.");
    }
    if (n == 2)
      print(
          db.update(
                      "update encounters set completed=true where due is not null and"
                          + " completed=false and id=? and patient in (select id from patients"
                          + " where active=true)",
                      number("Encounter ID", 1, Integer.MAX_VALUE))
                  == 1
              ? "Completed."
              : "No pending task.");
  }

  void outcome() throws SQLException {
    int id = patient();
    int visit = number("Encounter ID (see History)", 1, Integer.MAX_VALUE);
    LocalDate discharge =
        LocalDate.parse(
            db.one("select discharge from encounters where patient=? and id=?", id, visit)[0]);
    String result = "NO";
    if (confirm("Returned within 30 days (under 30)?")) {
      LocalDate date = LocalDate.parse(ask("Return YYYY-MM-DD"));
      if (date.isBefore(discharge)
          || !date.isBefore(discharge.plusDays(30))
          || date.isAfter(LocalDate.now()))
        throw new IllegalArgumentException("Outside observation period.");
      result = "YES " + date;
    } else if (LocalDate.now().isBefore(discharge.plusDays(30)))
      throw new IllegalArgumentException("Observation period still open.");
    db.update("update encounters set outcome=? where id=?", result, visit);
    print("Outcome saved.");
  }

  void history() throws SQLException {
    print(
        "Visit | Discharge | Probability | Doctor | Notes | Due | Completed | Outcome | Model"
            + " inputs");
    var list =
        db.rows(
            "select id,discharge,probability,reviewer,remarks,due,completed,outcome,features from"
                + " encounters where patient=? order by discharge desc,id desc",
            patient());
    if (list.isEmpty()) print("No encounters yet.");
    for (var row : list) print(String.join(" | ", row));
  }

  void analytics() throws SQLException {
    int low = 0, medium = 0, high = 0, unscored = 0;
    var rows =
        db.rows(
            "select (select probability from encounters where patient=p.id order by discharge"
                + " desc,id desc limit 1) from patients p where active=true");
    for (var row : rows)
      if (row[0].equals("-")) unscored++;
      else
        switch (Logistic.band(Double.parseDouble(row[0]))) {
          case "LOW" -> low++;
          case "MEDIUM" -> medium++;
          default -> high++;
        }
    print("Active patients " + rows.size() + " | Latest risk bands");
    print("Low " + low + " | Medium " + medium + " | High " + high + " | Unscored " + unscored);
    print("Visits | Reviewed | Open follow-ups | Recorded outcomes");
    print(
        String.join(
            " | ",
            db.one(
                "select count(*),count(reviewer),count(case when due is not null and"
                    + " completed=false then 1 end),count(outcome) from encounters where patient in"
                    + " (select id from patients where active=true)")));
  }
}
