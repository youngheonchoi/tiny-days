# Tiny Days backend

## Coupons

Administrators issue shared codes at `/admin/coupons`: points and any combination of active decoration, floor and toy catalog items. Baskets and animals are excluded. Codes are case-insensitive ASCII letters/digits/underscore/hyphen, 4–40 characters. Start/end times use Asia/Seoul; blank dates mean immediate/no expiry. A blank global limit means unlimited. Issued code/rewards/period/limit are immutable; administrators can stop/resume with version checks and view counts and the latest 50 personal receipts. Post the code and conditions in the existing board manually.

Members redeem through **내 정보 → 쿠폰 입력**, `POST /api/client/me/coupons` with `{code}`. The member must have a farm. The server grants points and inventory in the same transaction as the receipt under the shared member lock and coupon row lock. A `(member_id,coupon_id)` primary key prevents repeat grants; the coupon row serializes global limits. Repeated guesses are limited to 10 attempts per account per minute. An already-owned floor, inactive reward or quantity/point overflow cancels the whole redemption and leaves the coupon unused. Floors are permanently owned once; decoration/toy rewards stack. Coupon points increase the balance and total earned points, with no experience gain.

V41 retains shared definitions and non-identifying aggregate counts, deletes personal receipts on withdrawal, and prevents deleting referenced catalog items. Withdrawal does not replenish the global limit. Re-registering the same Google identity creates a fresh account that may redeem again within the remaining global limit. See `docs/account-withdrawal.md`.

## Policy pages and signup

`/privacy` and `/terms` are public policy pages; `/api/client/policies` reports the current document versions and whether registration is available. Review `docs/privacy-policy-draft.md` and `docs/terms-of-service-draft.md`, then run `node scripts/prepare-policies.cjs` from the repository root to regenerate the bundled policy fragments. Keep prior published versions and increment `LegalPolicyService.VERSION` when publishing changed documents.

New Google users remain in a short-lived login attempt until they accept the terms and declare that they are at least 14. The server verifies the login proof, document versions and declarations before atomically creating the member, Google connection and V37 agreement row. Existing members sign in normally. Age self-declaration is not identity-based age verification; resolve any additional applicable requirements before public registration.

Signup is available in every profile without an activation flag. Draft policy markers are informational and do not block registration. Current document versions, terms acceptance and the age declaration are still verified on the server. Finalize policy content before public release; no separate signup enablement setting is required.

Java 21 · Spring Boot 4.2.0 · JPA · Flyway · Thymeleaf. Administrator pages follow the layout of `D:\cyh\mokdo_admin`: a plain white workspace, left navigation, searchable tables and edit forms.

## Java package layout

Under `src/main/java/com/tinydays/backend`, files are grouped by role, with feature subpackages such as `animal`, `farm`, and `auth`:

| Package | Responsibility |
| --- | --- |
| `controller` | HTTP mappings, request/response handling, view models and controller advice |
| `service` | Business rules, transaction boundaries, ownership checks and member locks |
| `mapper` | JDBC SQL, result mapping and Spring Data JPA repositories, including JPQL queries |
| `entity` | JPA entities and domain enums |
| `dto` | Shared query results and API data types |
| `config` | Spring configuration and administrator bootstrap |
| `security` | Authentication filters |
| `storage` | Object storage and image validation |
| `util` | Shared parsing and form helpers |

JPA repositories retain their `Repository` names inside `mapper`; this organization does not introduce MyBatis. SQL belongs in `mapper`, and transactions coordinating multiple queries belong in `service`. Animal care catches up on authenticated reads and actions under the member lock; there is no periodic care scheduler.

## Start

1. Use JDK 21 for both Project SDK and Gradle JVM. The system terminal may still point to Java 8.
2. Set `DB_PASSWORD`, `SUPABASE_S3_ACCESS_KEY_ID`, `SUPABASE_S3_SECRET_ACCESS_KEY` in the IDE run configuration/process environment. Set `AWS_ENDPOINT_URL_S3`, `AWS_REGION`, and `S3_BUCKET` if different from the provided defaults. The `.env.example` file is documentation; Spring does not automatically load `.env`.
3. Log in using a registered, active administrator account. Additional administrators can be created under **관리자 관리 → 관리자 등록**. Real accounts use 3–50 lowercase letters, digits, dots, underscores or hyphens; passwords require at least 12 characters and at most 72 UTF-8 bytes. There are no hardcoded/default credentials or public administrator registration. Optional `ADMIN_LOGIN_ID`, `ADMIN_PASSWORD`, `ADMIN_NAME` environment bootstrap is available only for an empty administrator table and never resets existing accounts.
4. Set `SPRING_PROFILES_ACTIVE=local` (or activate `local` in the IDE). Run `./gradlew bootRun` (Windows: `.\gradlew.bat bootRun`) or run `BackendApplication` from the IDE.
5. Open http://localhost:8080/admin/login and log in using the administrator credentials above.

Flyway creates all five tables (`ad_admin`, `gm_animal`, `gm_animal_asset`, `gm_world_asset`, `mb_member`) with the single `V1__create_admin_and_animal_assets.sql` migration at startup. V2 was merged into V1 at the owner's request because production migrations have not been run. After V1 was applied, `V2__create_member_login_and_farm.sql` adds `mb_member_social`, `mb_member_session` and `gm_farm` for Google login and first-login farm naming. No database reset or Flyway repair is performed. JPA only validates the schema (`ddl-auto=validate`). Do not change an already-applied migration; add a new versioned SQL migration. Flyway clean is disabled. Use a separate local/test database for tests.

The local/dev profiles default to the development Supabase Session pooler at `aws-1-ap-northeast-2.pooler.supabase.com:5432`, username `postgres.dvceujarzjatdgohkgvk`, for IPv4 compatibility. Prod defaults to the production Session pooler at `aws-0-ap-northeast-2.pooler.supabase.com:5432`, username `postgres.buizbkzmmnyfiuodnevz`. All use database `postgres`, TLS (`sslmode=require`) and the separate `DB_PASSWORD`. Optionally override `DB_JDBC_URL` and `DB_USERNAME`; remove old overrides to use profile defaults. Spring does not automatically use `DATABASE_URL` / `DATABASE_URL_POOLED`. Use session mode (port 5432) for this backend and Flyway. Do not embed user or password in the JDBC URL, since URL values can override the separate datasource credentials.

## Admin features

- `/admin`: empty dashboard (heading and navigation only).
- `/admin/accounts`: search/paginate administrators, register accounts, edit names, change passwords (blank keeps the old hash), suspend/reactivate. Login IDs are immutable. Current administrators cannot suspend themselves. Status edits are serialized, and inactive DB administrators lose access on the next request.
- `/admin/animals`: search, page, create, edit, enable/disable and delete animal definitions.
- `/admin/animals/{id}`: upload, replace, preview and delete sprite sheets.
- `/admin/structures`: search, paginate, create, edit, enable/disable and delete structure objects (e.g. signs, lamps and decorations); upload/replace PNGs and preview animations.
- `/admin/maps`: the same operations for ground tile assets. Frame width/height describe one tile; a static tile uses frame count 1. This is an asset catalog; map composition/placement editing is not included.
- Structure and tile definitions share `gm_world_asset`, separated by `STRUCTURE` / `MAP_TILE`. Codes are unique within each type. URLs cannot read, modify or delete an asset from the other type. Metadata may be registered before a PNG; the list shows missing uploads explicitly.
- `/admin/members`: search by email/nickname, paginate, filter by normal/suspended status, view details, change nickname and suspend/reactivate. IDs, email, join time and last login are read-only. Admin accounts stay separate in `ad_admin`; this UI cannot grant administrator access. Member deletion/manual registration is not provided.
- Edit forms check a version value so a stale page cannot overwrite newer changes. World asset uploads use the same version check and preserve existing PNGs when validation/storage/DB writes fail.
- Each animal uses one common PNG + JSON sprite sheet. Re-upload replaces the existing sheet; growth stages and separate action uploads are no longer part of the admin form. The JSON defines standing directions, walking and eating. Previously registered extra files remain available as archived assets, and the admin list and client use the same common sheet. Legacy database stage columns remain solely for compatibility with existing migrations and data; client APIs do not expose growth stages.
- PNG only, up to 8MB and 4096×4096px. Frame width/height up to 2048px; up to 256 frames; 1–30 FPS. Frames are read left-to-right and then top-to-bottom. For a still image, use frame count 1 and its actual dimensions.
- Images are re-encoded after validation; originals are stored in the configured private S3-compatible bucket under generated keys. Admin image previews are served through authenticated backend routes. No public storage ACL or secret is sent to the browser.
- S3 uses path-style addressing and Supabase Seoul (ap-northeast-2) by default. local/dev use the development storage endpoint; prod uses production. Supply the selected project S3 access keys through SUPABASE_S3_ACCESS_KEY_ID and SUPABASE_S3_SECRET_ACCESS_KEY, not Supabase API keys. Bucket creation is not performed by the application.

The desktop preview still draws its local placeholder assets; these management screens do not automatically replace the in-game sign, clouds or floor. Client asset retrieval and placement will need their own API integration.

Google login registers verified Google subjects in `mb_member_social`, records login times, and checks `mb_member.active` on every bearer API request. Suspended users cannot complete login or use existing sessions. No sample members are inserted into production.

Requests use `Map<String, String>`; there are no request/response DTOs. Required fields, lengths, enums, frame dimensions and numbers are validated explicitly. Database entities are JPA classes. The UI renders escaped Thymeleaf values.

## Access and operations

Administrator password authentication is separate from end-user Google OAuth. Google credentials are not needed to open administrator pages. End-user Google OAuth uses a separate security chain and bearer-token client API. All `/admin/**` management routes require `ROLE_ADMIN`, except the login page. Other unimplemented routes are denied. Login, logout and modifying actions retain CSRF protection. Inactive/deleted administrators lose access on their next admin request. Sessions expire after 30 minutes of inactivity. Set `SESSION_COOKIE_SECURE=true` when deployed over HTTPS.

New uploads are removed if the database transaction rolls back; replaced/deleted files are removed after the database commits. If storage cleanup fails, a warning identifies the generated object key for later cleanup. DB and S3 cannot share an atomic transaction, so a process crash during upload can leave an unreferenced object to clean up later.

Tests use an isolated H2 database and mocked object storage, without touching Supabase or uploading production files. Run `.\gradlew.bat test`. Public production login rate limiting/MFA should be configured at your gateway as appropriate before exposing the admin console.

Schema names follow `docs/tiny_days_wiki/db-naming.md`: entity-specific IDs, `reg_dtm`/`mod_dtm` timestamps, explicitly named PK/FK/UNIQUE/CHECK/indexes, and Korean `COMMENT ON` descriptions for every table and column. Ownership and its history are removed with the containing farm; catalog references are preserved by foreign keys.


## Google login and client API

Login starts (`POST /api/client/login-attempts`) allow at most 10 requests per client IP in any rolling 60 seconds. Excess requests return JSON with a Korean retry message, HTTP 429 and `Retry-After` seconds. Polling, signup, cancellation and game APIs are unaffected. The single-instance limiter uses a 60-second request window and stores IPs and timestamps only in memory, purging expired entries each minute (up to about 120 seconds after the last request) and caps address storage at 10,000 entries; new addresses receive 429 while that cap is full. Restarting clears the counters. This limits individual sources, not distributed denial-of-service attacks.

For the single Lightsail server, prod trusts forwarded client IPs only from a loopback reverse proxy. Run Nginx on the same host, keep backend port 8080 inaccessible from the internet and overwrite the forwarding header with `proxy_set_header X-Forwarded-For $remote_addr;` in its proxy location. Untrusted remote senders cannot select their own IP with forwarding headers. If a different proxy topology is used later, explicitly review its trusted addresses rather than trusting all forwarded headers. Direct connections are limited using their socket IP.

- Google Cloud OAuth client type: Web application. Authorized redirect URI: `http://localhost:8080/login/oauth2/code/google` locally. For deployment, set `GOOGLE_REDIRECT_URI` to the exact HTTPS callback and register it in Google Cloud.
- Configure `GOOGLE_CLIENT_SECRET`; optionally override `GOOGLE_CLIENT_ID`. Blank secret leaves administrator pages usable but starting game login returns a controlled 503. Never put the secret into Electron/Vite.
- `POST /api/client/login-attempts` accepts a Map with `challenge` (SHA-256 hex). The client opens `/auth/desktop/start?attempt={id}` in an external browser, then polls `POST /api/client/login-attempts/{id}/exchange` using its original random `verifier`. Attempts expire in five minutes, require proof and can only issue one session. OAuth codes, provider tokens and the app token are never written into browser URLs.
- `GET /api/client/me`: bearer-authenticated nickname and nullable `farmName`. `POST /api/client/farm`: Map `{name}` creates the first farm once, trims whitespace, rejects empty/control characters or names over 20 UTF-16 code units, and returns the saved profile. Duplicate submissions preserve the original farm. `POST /api/client/logout` revokes the presented session.
- Tokens expire after 30 days; DB stores only SHA-256 token hashes. Expired rows in `mb_member_session` are deleted automatically after startup and every hour after the previous cleanup finishes, in one transactional delete using `expires_dtm <= cleanup start`. Valid sessions, accounts and farms are preserved. Records accumulated while the server is stopped are cleaned after restart. V39 indexes the expiry column. Withdrawal still deletes all of that member's sessions immediately within its existing transaction.
- Google subject is authoritative. A different Google subject is never linked to an existing member solely by email; conflicts are rejected. Existing members created outside Google registration require a deliberate migration/linking flow.
- Tests use locally constructed OIDC principals and mock handoffs, not real Google credentials. The live Google consent/callback flow still requires the Cloud Console client and backend process environment.
- Handoffs currently use a bounded in-memory registry (maximum 1000 active attempts) for a single backend instance. For multiple instances, use shared storage/sticky routing and add deployment-level request rate limiting.

## Animal care and evolution

See [the project wiki](../docs/tiny_days_wiki/README.md) for the current care, hourly state changes, hospital, built-in feeding, item shop, shared care rewards and weighted evolution rules. V12 adds the schema without resetting existing ownership or assets. Restart the backend and desktop app after updating. Configure care rewards, items and evolution candidates in the admin before using them.

V21 removes legacy food catalog entries, inventory, purchase history, and the food definition/drop tables. Feeding is now built in: click to drop a brown 8×8px dot; hungry animals eat it, and uneaten dots disappear after 30 seconds. Restart the backend to apply the migration.

`GET /api/client/me/overview` returns the signed-in member’s account dates, farm grade progress, current animal care summaries, collection/adoption/evolution statistics, inventory and toy-grade quantities, species distribution, and twelve recent persisted activities. The endpoint locks the member and updates hourly care state before calculating statistics. It supports members without a farm and the maximum grade. Counts are scoped to the authenticated member; unsaved lifetime feeding/petting totals are not inferred.

## 게시판

V25에서 공용 gm_board_post 테이블을 생성한다. 관리자 /admin/board에서 공지사항·이벤트·업데이트·일반 라디오 분류, 제목(120자)·본문(10,000자)·공개 여부를 등록/수정하고 삭제한다. 수정/삭제는 version으로 동시 수정 충돌을 확인한다. GET /api/client/posts?page=0은 공개 글을 최신순 페이지당 7개로 반환하고 GET /api/client/posts/{id}는 공개 본문만 제공한다. 본문은 HTML 실행 없이 일반 텍스트와 줄바꿈으로 표시한다. 공용 게시물은 회원탈퇴 시 보존한다. 앱 대시보드 첫 카드에 목록과 이전/다음 페이지 버튼, 상세 모달을 제공한다.

## Environment profiles

There is no shared application.properties. Each main profile contains complete settings:

- local: Supabase development DB/storage defaults, localhost callback/origins, optional secure cookies.
- dev: deployed beta environment; Supabase development DB/storage defaults; explicit OAuth client ID/callback and origins; secure cookies required.
- prod: production; Supabase production DB/storage defaults and secure cookies. Supply separate passwords and S3 credentials for dev and prod.

Select the profile explicitly; there is no default profile. In PowerShell:

```powershell
$env:SPRING_PROFILES_ACTIVE = 'local'
.\gradlew.bat bootRun
```

For deployment set SPRING_PROFILES_ACTIVE=dev or prod in the process/container environment. Set DB_PASSWORD, SUPABASE_S3_ACCESS_KEY_ID, SUPABASE_S3_SECRET_ACCESS_KEY, GOOGLE_CLIENT_ID, GOOGLE_CLIENT_SECRET, GOOGLE_REDIRECT_URI and CLIENT_ORIGINS. DB_JDBC_URL, DB_USERNAME, AWS_ENDPOINT_URL_S3, AWS_REGION and S3_BUCKET are optional overrides. Existing environment values take precedence over profile defaults; remove obsolete Neon values. Spring does not load .env automatically.

The test profile has complete isolated H2/mock-storage settings. Run tests without activating local/dev/prod.

Withdrawal review: this split adds no tables, member references or storage objects and changes no deletion, anonymization or retention behavior. Existing withdrawal regression tests remain applicable. Any later database or asset migration must preserve current deletion state.

Switching endpoints does not copy database rows or storage files. On an empty database Flyway runs the existing migrations. Copy any retained images under their existing object keys into the private tinydays bucket before serving their database records. Google authentication remains managed by Spring Boot.

If JAVA_TOOL_OPTIONS or IDE VM options include `-Djava.net.preferIPv4Stack=true`, Java cannot use an IPv6-only direct DB endpoint. Use the project's Session pooler connection values, or remove that option only when the host network supports IPv6.

## 산책과 장난감 수급

V40 adds shared walk places/reward weights and personal walk receipts. Configure places and toys at `/admin/walks`; no places are seeded automatically. Authenticated `GET /api/client/farm/walks` lists available places, owned animals and recent returns; `POST` accepts `{id, placeId, requestId}` and starts a one-hour walk. Return stats and inventory rewards settle together under the member lock on the next authenticated animal/walk read. Toys are excluded from shop listings and purchase requests; `/api/client/farm/animals/equipment` retains owned toy metadata. See `docs/tiny_days_wiki/animal-care.md` and `docs/account-withdrawal.md` for care and retention rules.
