SipSync Cafe Kiosk (Java Swing)

HOW TO RUN
 - Command line: run run.bat (Windows) or run.sh, from this folder.
 - IDE (NetBeans/IntelliJ/Eclipse): open this folder as a project, set src as the source folder,
   run Main.java. The working directory must be the project folder (the one containing "images").

LOGINS (hard-coded, one per role)
 Staff / Barista : staff / staff123
 Administrator   : admin / admin123

ORDER FLOW
 Pending -> Preparing -> Ready -> Served. Staff must confirm payment before an order can be set to Preparing.
 Staff can cancel an order that has not been paid (it becomes Cancelled, cannot be paid or prepared, and is
 not counted in sales).

ADMINISTRATOR SCREENS
 Manage Menu     - add items, edit prices, mark items available or unavailable.
 Daily Sales     - today's paid orders. Click an order to see its receipt.
 Sales Analytics - charts and totals for Today, Yesterday, This Week (Monday to today), This Month, All Time,
                   a date range or a month. Only paid orders are counted. Export CSV saves the report.

SAVED DATA
 The app saves two files in the folder it runs from (the project folder):
   sipsync_orders.txt - every order, so sales history is still there the next time the kiosk is opened.
   sipsync_menu.txt   - the menu (added items, edited prices, availability).
 Changes made by staff or the administrator are saved right away. The app also saves every 2 seconds
 and when it closes. To start fresh, close the app and delete either file (without sipsync_menu.txt the
 default menu comes back). Both files are listed in .gitignore, so test data is not uploaded to GitHub.

NOTES
 - Quiz results that are not on the menu map to the closest menu item (edit the table in PersonalityQuiz.java).
 - Sales are counted on the date the order was placed.
