# CareSync | Diabetes readmission

A single-terminal Java application for fictional patient records, review and follow-up.
Core Java 17+, JDBC and the frozen UCI296-LR-1.0 logistic regression model.
No web server, browser, Maven or second terminal.

## Windows quick start

Download the repository ZIP, extract it and open the folder containing run.cmd in VS Code.
Open Terminal > New Terminal in that folder. With a JDK installed, run

    .\run.cmd

On Linux or macOS run `sh run.sh`. In Windows Command Prompt, run `run.cmd`.
Use an interactive terminal for passwords. Each character shows as `*` and Backspace removes one star.
On Windows the Java program starts the built-in Windows PowerShell key reader automatically in the same console.
On Unix it uses stty. If masking is unavailable in an interactive console, the Java hidden prompt takes over.
Avoid IDE output panes and redirected input for real passwords.

Menus show one option per line. Select by number. For prompts such as gender or insulin, you can also type the displayed value.
The welcome menu appears after administrator setup.

    1. Login
    2. Sign up
    3. Exit

Patient browsing shows five records per page. Each record lists its fields vertically.

On first launch choose and confirm a private password of 12 or more characters for **admin**.
The local database starts with 1,000 generated patients and encounters. The records are fictional.
Use only invented data. Local files are unencrypted and accessible to the computer's owner.

## Try the workflow

1. Choose 2 to sign up. Try Dr. Nivas Puli, nivas@example.com, username nivas, your own password, role 1.
2. Choose 1 and log in as admin. Choose 13, enter nivas and confirm yes. Choose 12 to log out.
3. Log in as nivas. Choose 11 for analytics or 2 to browse. Choose 7 and enter patient ID 1 for an immediate prediction.
4. To reproduce a reference case, choose 1 to register a fictional patient aged 62, Female. Use - for optional phone and address. Note the new numeric ID.
5. Choose 6 and enter the ID. In this sample there are no urgent symptoms. Press Enter for today's discharge. Enter one value per prompt in order

       7
       3
       1
       0
       13
       5
       36
       >7
       Norm
       Steady
       No
       Yes

6. Choose 7 or 8 with that ID. Expected result 18.86%, LOW, NO and educational guidance. Both options score the latest discharge and display the associated guidance.
7. Choose 9 for doctor review, 10 for follow-up, 15 for history and 14 for an observed outcome. Use 0 to exit. Type /back at ordinary prompts to cancel.

Doctors alone enter reviews. Staff can manage records and follow-up. Administrators approve requests and can archive patients with option 5. Archiving retains history. Each encounter stores its feature snapshot, latest review, follow-up and outcome. Account passwords use PBKDF2-HMAC-SHA256 with independent random salts and 600,000 iterations.

## Transfer existing H2 records to MySQL on Windows

Use this once, before launching CareSync against an empty MySQL database.
The transfer copies local accounts (including password hashes and approval status),
patients, and encounters with their existing IDs. Run only against your own local demo database.
Keep database files, passwords and backups private.

1. Exit CareSync on every terminal. Keep the original project folder with data/console.mv.db.
2. In MySQL Workbench connect to the local server and run the following query.

       CREATE DATABASE IF NOT EXISTS careconsole CHARACTER SET utf8mb4;
       SELECT CURRENT_USER(), @@port;

3. From CMD in the original project folder run `transfer-mysql.cmd`. The first run may need internet access for Connector/J.
   Use the port from Workbench (press Enter for 3306), the MySQL username before the @ sign and that account's MySQL password.
4. Wait for the commit message and matching H2 and MySQL totals. In Workbench refresh Schemas, open a new query tab and run

       USE careconsole;
       SHOW TABLES;
       SELECT COUNT(*) AS total_accounts FROM accounts;
       SELECT COUNT(*) AS total_patients FROM patients;
       SELECT COUNT(*) AS total_encounters FROM encounters;
       SELECT * FROM patients ORDER BY id DESC LIMIT 10;

The source opens read-only. All three destination tables must be empty. The copy uses one transaction and checks all row counts before commit.
If the transfer fails, newly created empty tables may remain. If the destination already has data, the tool stops without replacing it.
This is a snapshot. To keep working in MySQL after copying, set these in each new CMD session, adjusting the port and username to your local MySQL settings.

    set "CARE_URL=jdbc:mysql://localhost:3306/careconsole"
    set "CARE_USER=careconsole"
    run.cmd

The normal launcher defaults to H2 when CARE_URL is unset. There is no automatic synchronization between the databases.

## MySQL 8.4

Default storage is a persistent H2 file under data/. MySQL is a separate database with its own accounts and sample data. Switching does not transfer records. For MySQL, run these statements once as a database administrator, replacing the password placeholder first.

    CREATE DATABASE careconsole CHARACTER SET utf8mb4;
    CREATE USER 'careconsole'@'localhost' IDENTIFIED BY 'REPLACE_WITH_A_UNIQUE_PASSWORD';
    GRANT SELECT, INSERT, UPDATE, CREATE, REFERENCES ON careconsole.* TO 'careconsole'@'localhost';

In PowerShell run these lines separately

    $env:CARE_URL="jdbc:mysql://localhost:3306/careconsole"
    $env:CARE_USER="careconsole"
    .\run.cmd

Enter the MySQL password at the prompt. The MySQL driver downloads from Maven Central on first use. If offline, place the official mysql-connector-j-9.7.0.jar in lib/ first. Drivers.java checks its SHA-256. CARE_PASSWORD is optional for automation. To return to H2, open a fresh terminal with no CARE_ variables set. In MySQL Workbench, inspect the tables using

    USE careconsole;
    SHOW TABLES;
    SELECT id, full_name, age FROM patients LIMIT 20;
    SELECT patient, discharge, probability FROM encounters LIMIT 20;

## Model and checks

The original CareSync logistic.json and fixtures.json are preserved. Logistic.java contains the same coefficients and category order for offline Java inference. Seven standardized numeric features and seven one-hot categorical fields produce 35 inputs. The sigmoid converts the weighted sum to probability. LOW is below 30%, MEDIUM starts at 30%, HIGH starts at 70%. The separate YES flag starts at 50% for the classroom demo. These are illustrative cutoffs. Guidance uses rules, not generated treatment plans.

After compiling with the launcher, run `java -cp out Logistic` to compare all four original probabilities within 1e-12.

For password display checks after compiling, run

    javac -cp out -d out tests/MaskedInputTest.java
    java -cp out MaskedInputTest

Source dataset: [Diabetes 130-US Hospitals for Years 1999–2008](https://doi.org/10.24432/C5230J), Strack et al., UCI Machine Learning Repository, CC BY 4.0. Model from [CareSync](https://github.com/Vthilakraj/CareSync). Held-out AUROC approximately 0.64. The 50% threshold missed 1,714 of 1,745 positive cases in the original evaluation. Never use this demo for clinical decisions.

The bundled unmodified H2 2.3.232 driver is distributed under MPL 2.0. See H2-LICENSE.txt and [corresponding source](https://repo.maven.apache.org/maven2/com/h2database/h2/2.3.232/h2-2.3.232-sources.jar).
