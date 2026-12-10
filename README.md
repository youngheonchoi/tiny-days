# Tiny Days

Phaser + Electron desktop farm with Google login and a Spring Boot backend. The repository root is the app root; do not create another `tiny-days` folder inside it.

## Requirements and commands

- Node.js 22.12+ (supported Node.js LTS recommended), npm, Windows 10/11.
- `npm install` — install dependencies.
- `npm run dev` — Vite + Electron dashboard. Log in with Google, name your farm on first login, then use the preview button to open the transparent farm.
- `npm run dev:web` — browser-only dashboard at http://127.0.0.1:5173. Farm preview: `/?view=farm`.
- `npm run typecheck` — TypeScript checks.
- `npm run build` — renderer production build.
- `npm start` — run Electron against the production build (run build first).
- `npm run pack` — create an unpacked desktop app in `release/`.
- `npm run dist:win` — build a Windows NSIS installer in `release/`. Production signing and automatic updates are not configured yet.

## Layout

```text
tiny-days/
  electron/          # Main process, sandboxed preload, window IPC
  src/
    api/client.ts    # Spring Boot fetch adapter
    ui/              # React dashboard
    game/            # Phaser transparent desktop farm
  scripts/dev.cjs    # Starts and stops Vite and Electron together
  public/            # Local static assets
  backend/           # Spring Boot / JPA / Flyway / Thymeleaf admin
```

## Current behavior

Google authentication opens the default browser. Users create a farm before opening the desktop farm. The backend saves one farm per member. Logout hides the desktop farm; a farm cannot be opened from the tray before login/onboarding. The farm displays owned animals using the same registered sprite previews as the animal list, refreshed when opened, after adoption, and periodically while visible. Animals without registered images are omitted with a notice. The procedural quokka and temporary feeding counter have been removed.

The farm is anchored to the bottom of the selected display's work area (excluding the taskbar). It selects the display containing the dashboard when first opened, reacts to display changes, and keeps the animal's size fixed. Empty space and the ground pass mouse clicks through; animals and the toolbar accept clicks. Transparent-window behavior and elevated applications can differ on Windows; verify on target machines. A fixed 1,200px world supports horizontal scrolling in narrower windows; persistent display selection and startup behavior are future work. Closing the dashboard hides it to the Windows system tray and keeps the farm running. Double-click the quokka tray icon to reopen the dashboard. Right-click the tray icon for dashboard, farm show/hide, and Exit actions. Exit closes all windows and the tray icon; use the farm menu button to return to the dashboard. Windows may place the icon in the hidden-icons overflow panel.

## Spring Boot integration

Run the existing Spring Boot app in `backend/`; see `backend/README.md` for environment variables. Configure the Google OAuth **Web application** client with the authorized redirect URI `http://localhost:8080/login/oauth2/code/google`. Set `GOOGLE_CLIENT_SECRET` in the backend process environment; the public client ID can be overridden with `GOOGLE_CLIENT_ID`. The backend is required for actual login and farm creation.

Electron uses `TINY_DAYS_API_BASE_URL` (default `http://localhost:8080/api/client`) in the main-process environment. The main process alone stores the bearer session, encrypted with the OS via Electron async safeStorage in `client-session.enc`; tokens and login proof are not exposed to the renderer. If secure storage is unavailable, the session lasts only for the current app process. Login exchange uses a random verifier, its SHA-256 challenge, a five-minute attempt and single-use redemption. Browser OAuth state/nonce and ID token verification are handled by Spring Security.

Browser-only development uses `VITE_API_BASE_URL` (default `http://localhost:8080/api`) and sessionStorage, scoped to the current browser tab. Vite variables are public build-time configuration; never put client secrets there. CORS allows the exact local development origins via `CLIENT_ORIGINS`; bearer client APIs do not use implicit cookies. Admin form login retains CSRF protection and remains separate. Packaged renderer requests go through the narrow IPC bridge, without disabling Electron web security.

Use HTTPS for deployed backend URLs. Update the exact CSP API/CDN origins in `index.html` when using the browser build against production hosts. The current OAuth handoff registry is in memory; use one backend instance/sticky routing until it is moved to a shared store.

The server should own animal ownership, inventory, money, growth, transaction rules, and daily visitors. The client draws and animates the results. Assets downloaded from a future CDN can be cached locally, but cannot be treated as secret.

## Build distribution

The public introduction page is served at `/` by Spring Boot using `templates/website/index.html` and the self-contained assets in `static/website/`. It ships with the backend; no separate frontend build is required. The existing administrator pages remain at `/admin` and require administrator login. Its Windows download button serves `/website/downloads/Tiny-Days-Setup.exe` without login.

Run `npm run dist:win`, then `node scripts/prepare-website-installer.cjs` before building/deploying the backend. The copy script places the current version's NSIS installer in `backend/src/main/resources/static/website/downloads/` and verifies its checksum. Generated EXE files are excluded from Git, so repeat this step on the packaging machine for each release. The backend build includes the prepared installer. There is no upload or release-management UI. Until a production API URL is configured in the packaged app, the installer connects to `http://localhost:8080/api/client`.

Only `dist/`, `electron/`, and `package.json` are included in the installer; `backend/` and environment files are excluded. Deploy Spring Boot and the database separately. Before public distribution, configure a proper app icon, publisher/signing identity, production API/CSP, and update delivery.

## Dependency maintenance

Phaser 3.90 is used for its established Canvas/WebGL API. The build-tool minimatch dependency is overridden to ^11.0.1 to address a reported denial-of-service advisory; packaging was verified with this override. npm audit reported zero vulnerabilities at setup time. Keep the lockfile committed.

## Farm placement

The farm world is 1,200 logical pixels wide. A new desktop window starts at that width (or the available work-area width on smaller displays), centered above the taskbar. Drag the left or right edge grip to resize the window between 500 and 1,200 pixels, within the selected display, and drag the center grip to move it horizontally. Height stays at 128px and vertical position stays pinned above the taskbar, including during diagonal cursor movement. Saved window widths are restored within these limits.

When the window is narrower than the world, use the left/right buttons, horizontal range control, or wheel over that control to explore the farm. The range also supports keyboard navigation. Animals, decorations, floor, food and gifts share the fixed world coordinates; narrowing the window reveals a smaller section without squeezing the layout or shrinking animals. All eligible animals remain rendered, including offscreen animals. A basket arrival button moves the view to the basket. Menus and the farm sign remain attached to the window. Friend visits use the same world width and decoration positions.

Existing decoration ratios are interpreted across the 1,200px world without rewriting saved data. Their relative layout remains, but their initial pixel spacing may differ from the previous window-dependent layout. View offsets are temporary and reset when a farm view is opened. Run `npm run test:farm-ui` after building for the isolated 40-animal renderer regression, including resizing, scrolling, food placement, decoration dragging, basket collection and friend visits.

Focused grips support left/right arrow keys (10px; Shift: 40px). Layout is saved per display in Electron's userData directory as farm-layout.json and restored on the next launch. Saved ratios are adapted to resolution/work-area changes. No dashboard width slider is used. Older farm-settings.json width preferences are ignored. Dragging does not move the farm between displays; the display containing the dashboard is selected when the farm is first opened.

## Animal care and evolution

See [the project wiki](docs/tiny_days_wiki/README.md) for the current care, hourly state changes, hospital, built-in feeding, item shop, shared care rewards and weighted evolution rules. V12 adds the schema without resetting existing ownership or assets. Restart the backend and desktop app after updating. Configure care rewards, items and evolution candidates in the admin before using them.

V21 removes legacy food catalog entries, inventory, purchase history, and the food definition/drop tables. Feeding is now built in: click to drop a brown 8×8px dot; hungry animals eat it, and uneaten dots disappear after 30 seconds. Restart the backend to apply the migration.
