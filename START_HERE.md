# RideCircle — fresh start

A small, complete university Java project. Read this file and REQUIREMENTS.md. The only visual authority is reference/RideCircle_3.6_Native_Surface_Preview.html. Screenshots and extracted assets support it; they are not separate designs.

## Prompt for Codex (first session)

Build RideCircle in this new folder using Java 21, native JavaFX 21, Core Java, JDBC, MySQL and Maven. It is a university project: equal priorities are a faithful UI, working features, readable code and meaningful Java/SQL fundamentals. Do not build an enterprise application.

Read REQUIREMENTS.md and inspect the approved HTML, including its interactions. Use the existing implementation only as an optional read-only reference if I supply its path. Reuse correct SQL, transaction logic and useful tests where appropriate, but do not import the old UI or accumulated architecture. Keep the old project and database untouched. Create a separate new demo database and separate test database. Never overwrite old data or commit credentials.

Start with the database and Core Java backend. Use a simple model / DAO / service / UI organization; no Spring, web server, ORM, dependency injection framework, WebView or unnecessary layers. Use OOP, collections, enums, exception handling, JDBC prepared statements, relational SQL, transactions, concurrency control and exact money calculation naturally. Do not force concepts into the code. Keep names and methods understandable to a student. Verify a representative Instant card in native JavaFX early (small visual proof, not the whole frontend), then complete backend work first.

Implement the schema, seed scripts, authentication, rides, membership, Circle, invitations, journey lifecycle, notifications and contact privacy. Implement business rules in Java services and use database transactions for related mutations. Test against MySQL, including two users competing for the last seat and one user trying to confirm overlapping journeys. Preserve working tests when reusing logic. Do not fake completed functionality.

Once the backend is working and tested, stop this first session at a clean handoff; provide a short status, run commands and key service entry points. No lengthy planning or reports. If the available budget runs low, finish the current task safely and state what remains. Do not begin a broad frontend rewrite in the first session.

## Prompt for Codex (second session, same new folder)

Continue this RideCircle project. Read REQUIREMENTS.md and inspect the actual backend and final approved HTML. Build the native JavaFX frontend to match reference/RideCircle_3.6_Native_Surface_Preview.html, not a generic dashboard. The reference/assets folder contains the actual extracted SVG icons, logo glyph, home art, sample cover and CSS. Reuse them; do not invent alternatives. Use reference/screenshots for visual comparison. The HTML remains a reference only; no WebView.

Build the common shell, typography, CSS, buttons, cards, seat indicators and animation helpers. Perfect Instant first using real service results. Run the JavaFX app, compare against the reference at the same size and correct visible differences before copying the components to Trips and the other screens. Then complete all screens and dialogs and wire every action to the existing backend. Keep database work off the JavaFX thread (Task or ExecutorService), update controls on the FX thread, and stop polling on logout. Do not rebuild the working backend unless a specific bug requires it. Use the actual HTML's layout, colors, dimensions, icons, text, gradients, shadows and motion, rather than older descriptions. Adapt only effects that cannot be reproduced exactly in JavaFX. For login/register and functional states not shown in the HTML, extend its visual style consistently.

Check the actual running application, not just code or screenshots of the HTML. Test main workflows with multiple demo accounts; verify persistence, transactions and concurrency. Fix meaningful differences, broken actions and unreadable code. Keep the project simple, provide a short README with setup/demo steps and point me to the classes demonstrating Java/SQL concepts. Finish when the app looks like the approved demo, features work, code is readable and the app is ready for a university demonstration. No additional features or enterprise work.
