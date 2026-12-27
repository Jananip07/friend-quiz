# CTF – Secret Personality Quiz (10-Question Edition)

Separate 10-question quiz app with its **own database (`ctf_friend_quiz`)** and **own admin dashboard (`admin.html`)**.

- Stack: Java 17, Jakarta Servlet 6.0, JDBC, MySQL 8.0 / TiDB Cloud Starter, Maven, Apache Tomcat 10.1, HTML5, CSS3, Vanilla JS.
- Flow: Welcome + Consent → 10 Questions (one at a time) → Suspense screen (`Reveal the result 😬` button only) → Saves permanently to MySQL/TiDB → Confetti + `😎🔥 SUMMA ONNU ILLA! 💻⚡` + exact Tamil roast message + all 10 answers.

## 1. Database Setup (`ctf_friend_quiz`)

Run [database/schema.sql](database/schema.sql) in TiDB Cloud SQL Editor (create database first, refresh schemas, select `ctf_friend_quiz`, then run `CREATE TABLE`).

## 2. Environment Variables (Render / Tomcat 10.1)

| Key | Value |
| --- | --- |
| `PORT` | `10000` (Render) |
| `CTF_DB_URL` | `jdbc:mysql://<TIDB_HOST>:4000/ctf_friend_quiz?useUnicode=true&characterEncoding=UTF-8&connectionCollation=utf8mb4_unicode_ci&serverTimezone=UTC&sslMode=VERIFY_IDENTITY&enabledTLSProtocols=TLSv1.2,TLSv1.3` |
| `CTF_DB_USER` | `<TIDB_USERNAME>` |
| `CTF_DB_PASSWORD` | `<TIDB_PASSWORD>` |
| `CTF_ADMIN_USER` | `<FRIEND_ADMIN_USERNAME>` |
| `CTF_ADMIN_PASSWORD` | `<FRIEND_ADMIN_PASSWORD>` |

## 3. Build Locally

```powershell
mvn clean package
```

Outputs `target/ctf-friend-quiz.war`.
