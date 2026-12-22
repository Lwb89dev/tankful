# Changelog

## 0.2.0

Interactive charts, reordered data across Home, Insights, Garage, and Timeline, and UX and reliability fixes.

- **Interactive charts**: Consumption, secondary fuel, and distance-per-spend charts now support tap and horizontal drag scrubbing with a live inspector card (date, exact metric, delta vs. period average, fuel/distance detail, low-confidence badge, and quick jump to the refuel), proper Y-axis tick scaling, average and official baseline reference lines, and an interactive stacked monthly spend bar chart (fuel vs. other expenses and maintenance).
- **Reordered Insights and Timeline**: Insights splits Charts and History into a segmented switcher, defaults to All time so charts populate immediately, orders range chips chronologically, shows period spend/distance/interval summaries, and syncs the collapsible interval list with the chart. Timeline adds live search without raw ID dumps, category filters, month grouping, and full details with edit and delete support for refuels, standalone expenses, and maintenance.
- **Home and Garage UX**: Switching the active vehicle now propagates reactively across every screen. Home adds a one-tap vehicle switcher, recent-trend sparkline, quick-log actions (Refuel, Odometer, Expense, Maintenance), labeled 2×2 KPI tiles respecting metric/imperial units, and recent activity. Garage keeps the active vehicle first, removes alphabetical currency-string sorting, adds active/edit/delete actions, and opens a dedicated vehicle details screen (nickname, plate, `L/100 km` vs `km/L` economy preference, purchase price, official combined figure, catalogue switch, and soft delete with child tombstoning).
- **Forms, reminders, settings, and bug fixes**: Fixed duplicate `+`/`−` signs on the official comparison line, reactive vehicle/odometer state in editors, refuel entry supporting unit price, amount paid, or both, automatic resubmission on confirmation actions, date pickers and full type/toggle/delete support in Reminders, reactive conflict selection in Backup Import, one-shot export sharing in Settings, accurate Sync status toggle, manual vehicle entry fallback in the catalogue picker, and completed Italian translations.
- **Release signing**: Release builds read `../keystores/tankful/signing.properties` by default (overridable via `TANKFUL_SIGNING_FILE`).

## 0.1.0

First build of Tankful, a local-first Android logbook for a vehicle. The record stays on the phone.

- Refuels, odometer readings, expenses, and maintenance are stored in Room. A bi-fuel visit records petrol with LPG, or petrol with CNG, each with its own quantity and unit price. The total is the quantity times the unit price. A saved refuel can be corrected from Insights. The odometer is required on that form.
- Insights draws consumption from one full tank to the next full tank of the same fuel, and distance against spend. Units follow the phone: metric litres and kilometres, or imperial gallons and miles. Twenty currencies, with no exchange rates.
- Garage names the vehicle from the bundled official catalogue. The comparison uses the published EPA, ADEME, and EEA figures. Those tables keep their publishers' terms. The Tankful code is MIT.
- The station map uses MapLibre and the OpenFreeMap Liberty style. Search reads OpenStreetMap fuel and charging nodes from Overpass, up to the area on screen. Posted prices are the Italian MIMIT board when a station is within 300 metres. Stations outside Italy are shown without an invented price. A station can be handed to Roadstr as a destination.
- Optional Nostr sync encrypts vehicles, refuels, expenses, maintenance, and settings to your own key with NIP-44 before a relay sees it. Amber is the signer. A pasted nsec stays sealed in the Android Keystore and is not published. The on-device logbook file is SQLCipher. Sync stays off until you turn it on. Photos are not synced.
- Settings exports and imports that backup, shows the logged-in Nostr name and picture, marks each relay up or down, chooses the theme, edits the relay list, and opens the Lightning address `lwb89@blink.sv`, the same address Roadstr uses. If no wallet is installed, the address is copied. On the first run, Back steps back through the screens. On the first screen, Back closes the app.
- English is the source language. The app also ships Bulgarian, Croatian, Czech, Danish, Dutch, Estonian, Finnish, French, German, Greek, Hungarian, Italian, Latvian, Lithuanian, Polish, Portuguese, Romanian, Slovak, Slovenian, Spanish, Swedish, Simplified Chinese, Japanese, and Russian.
