import java.security.*;
import java.util.*;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

class Accounts extends Terminal {
  final Store db;
  String user, role;

  Accounts(Store db) {
    this.db = db;
  }

  String hash(String pass, String salt) throws Exception {
    var key = new PBEKeySpec(pass.toCharArray(), Base64.getDecoder().decode(salt), 600000, 256);
    try {
      return Base64.getEncoder()
          .encodeToString(
              SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                  .generateSecret(key)
                  .getEncoded());
    } finally {
      key.clearPassword();
    }
  }

  String newDigest() throws Exception {
    String pass;
    while (true) {
      pass = secret("Create password (12+ characters)");
      if (pass.isBlank() || pass.codePointCount(0, pass.length()) < 12) {
        print("Use at least 12 characters. Please try again.");
      } else if (!pass.equals(secret("Confirm password"))) {
        print("Passwords did not match. Please enter both again.");
      } else break;
    }
    byte[] b = new byte[16];
    new SecureRandom().nextBytes(b);
    String salt = Base64.getEncoder().encodeToString(b);
    return salt + ":" + hash(pass, salt);
  }

  void setup() throws Exception {
    if (db.rows("select username from accounts where user_role='ADMIN'").isEmpty()) {
      heading("First run");
      print("Set a private password for administrator 'admin'.");
      db.update(
          "insert into accounts"
              + " values('admin','Administrator','admin@example.invalid',?,'ADMIN',true)",
          newDigest());
    }
  }

  String username() {
    return required("Username", 40).toLowerCase(Locale.ROOT);
  }

  void signup() throws Exception {
    heading("Sign up");
    String name = required("Full name", 100),
        email = required("Email", 150).toLowerCase(Locale.ROOT),
        id = username();
    if (!email.matches("[^ @]+@[^ @]+[.][^ @]+") || !id.matches("[a-z0-9_.-]{3,40}"))
      throw new IllegalArgumentException(
          "Check email and username (3-40 letters, digits, dots, underscores or hyphens).");
    String digest = newDigest();
    String requested =
        number("Requested role\n  1. Doctor\n  2. Care staff\nChoose", 1, 2) == 1
            ? "DOCTOR"
            : "STAFF";
    db.update("insert into accounts values(?,?,?,?,?,false)", id, name, email, digest, requested);
    print("Account created. Awaiting administrator approval.");
  }

  void login() throws Exception {
    heading("Login");
    String id = username(), pass = secret("Password");
    var rows =
        db.rows(
            "select full_name,digest,user_role,case when approved then 1 else 0 end from accounts"
                + " where username=?",
            id);
    if (!rows.isEmpty()) {
      var a = rows.get(0);
      String[] parts = a[1].split(":");
      if (MessageDigest.isEqual(parts[1].getBytes(), hash(pass, parts[0]).getBytes())) {
        if (a[3].equals("0")) {
          print("Awaiting administrator approval.");
          return;
        }
        user = id;
        role = a[2];
        print("Welcome, " + a[0] + "\nRole: " + role);
        return;
      }
    }
    print("Incorrect username or password.");
  }

  void approve() throws Exception {
    var rows =
        db.rows("select username,full_name,email,user_role from accounts where approved=false");
    if (rows.isEmpty()) {
      print("No pending accounts.");
      return;
    }
    for (var row : rows) {
      heading("Pending account");
      fields(row, "Username", "Full name", "Email", "Requested role");
    }
    String id = username();
    if (confirm("Approve " + id + "?"))
      print(
          db.update("update accounts set approved=true where username=? and approved=false", id)
                  == 1
              ? "Approved."
              : "No pending account found.");
  }
}
