# ERSystem · Event Reservation System

ERSystem is a Java 21 and JavaFX desktop app for workshops, lectures and concerts. Participants can search events, compare standard and student prices, and reserve one seat per event. Staff can track attendance and ticket value. SQLite stores reservations locally through JDBC.

![Event schedule with prices, presenters and available seats](docs/images/events.png)

## Run in IntelliJ IDEA

1. Open the project folder, load [pom.xml](pom.xml) as a Maven project and select JDK 21 as the project SDK.
2. Wait for Maven to download the dependencies, then run **ERSystem** or [Launcher.main](src/main/java/io/github/asturis/ersystem/Launcher.java).

On Windows, you can also double-click [run.cmd](run.cmd) with JDK 21 configured. The first launch creates sample data in `%USERPROFILE%\.ersystem\events.db`. Changes persist between sessions.

## Demo accounts

Select a role on the sign-in screen to fill in its credentials. These shared accounts are for local demonstrations with sample data.

| Role | Login | Password | Access |
| --- | --- | --- | --- |
| Participant | Sam | Lee | Browse events, reserve tickets and cancel personal bookings |
| Manager | Morgan | Vale | Manage workshops, prices, bookings and workshop reports |
| Administrator | admin@example.com | Organize21! | Manage accounts, speakers and all event categories |

## Try a reservation

1. Sign in as **Participant**. Filter by **Seats available** and choose a workshop you haven’t booked.
2. Select **Reserve a seat**, choose **Student**, confirm the price and note the reference in **My bookings**.
3. Sign in as **Manager**. Search **Bookings** for the reference, then open **Report** to see occupancy and ticket totals. Cancel the booking to release the seat.

If the sample dates have passed, sign in as **Administrator** and add a future workshop first.

## Verification

With `JAVA_HOME` set to JDK 21, run `.\mvnw.cmd test` for the JUnit 5 domain and database tests. Run `.\mvnw.cmd "-Dscreens=true" package` on a desktop to include the JavaFX walkthrough and regenerate the screenshots. Tests use disposable databases.

[Practice report and illustrated manual](docs/ERSystem.pdf) · [Architecture and diagrams](docs/design.md) · [Typst source](docs/paper/main.typ)
