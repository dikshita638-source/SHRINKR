# SHRINKR

A full-stack URL shortener with a responsive mint, white, and coral interface. Create short links, optionally choose a custom code, track clicks, review live statistics, and manage saved links from a single dashboard.

## Tech stack

- Java 21
- Spring Boot 3.5
- Spring Web, Spring Data JPA, Bean Validation
- MySQL 8 (H2 for tests)
- Vanilla HTML, CSS, and JavaScript

## Features

- Shorten any HTTP or HTTPS URL
- Optional custom short codes with validation and duplicate detection
- Automatic 7-character short code generation
- Click tracking on every redirect
- Dashboard statistics: total links, total clicks, links added this month, and active links
- Saved links list with copy, open, and delete actions
- Responsive layout for desktop and mobile
- Loading, success, error, toast, and confirmation dialog states

## Prerequisites

- JDK 21 or newer
- MySQL 8 or MariaDB 10.4+
- Maven is not required because the Maven wrapper is included

## Quick start

Create the database:

```sql
CREATE DATABASE IF NOT EXISTS shrinkr;
```

Start the application from the project directory.

PowerShell:

```powershell
$env:DB_USERNAME="root"
$env:DB_PASSWORD="your-password"
.\mvnw.cmd spring-boot:run
```

macOS or Linux:

```bash
DB_USERNAME=root DB_PASSWORD=your-password ./mvnw spring-boot:run
```

Open [http://localhost:8080](http://localhost:8080).

The `url_mappings` table is created automatically on first run. The default JDBC URL also includes `createDatabaseIfNotExist=true`, so the database can be created automatically when the configured MySQL user has permission.

## Configuration

| Variable | Default | Purpose |
| --- | --- | --- |
| `SERVER_PORT` | `8080` | HTTP port |
| `DB_URL` | `jdbc:mysql://localhost:3306/shrinkr?...` | JDBC connection URL; `DATABASE_URL` or `SPRING_DATASOURCE_URL` is also accepted, including `mysql://user:pass@host:port/db` connection strings |
| `DB_USERNAME` | `root` | Database user; `DB_USER` / `MYSQL_USER` or the credentials in the connection string are also accepted |
| `DB_PASSWORD` | empty | Database password; `MYSQL_PASSWORD` / `DB_PASS` or the credentials in the connection string are also accepted |
| `DB_HOST`, `DB_PORT`, `DB_NAME` | `localhost`, `3306`, `shrinkr` | Alternative to a full URL (`MYSQL_HOST`, `MYSQL_PORT`, `MYSQL_DATABASE` are also accepted) |
| `APP_BASE_URL` | request base URL | Public base URL used in generated short links, for example `https://shrn.kr` |
| `APP_CORS_ALLOWED_ORIGINS` | `http://localhost:*,http://127.0.0.1:*` | Comma-separated cross-origin patterns |

Example with a custom database port and public base URL:

```powershell
$env:DB_URL="jdbc:mysql://localhost:3307/shrinkr?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
$env:APP_BASE_URL="https://links.example.com"
.\mvnw.cmd spring-boot:run
```

## Build and test

```powershell
.\mvnw.cmd test
.\mvnw.cmd clean package
java -jar target\shrinkr-1.0.0.jar
```

Tests use an in-memory H2 database and do not modify the MySQL database.

## API

### Create a short link

`POST /api/urls`

```json
{
  "originalUrl": "https://example.com/articles/spring-boot",
  "customCode": "spring-boot"
}
```

`customCode` is optional. If omitted, a 7-character code is generated.

Response `201 Created`:

```json
{
  "id": 1,
  "originalUrl": "https://example.com/articles/spring-boot",
  "shortCode": "spring-boot",
  "shortUrl": "http://localhost:8080/spring-boot",
  "clickCount": 0,
  "createdAt": "2026-11-13T12:30:00"
}
```

### List saved links

`GET /api/urls`

Returns all links, newest first.

### Redirect

`GET /{shortCode}`

Returns `302 Found` with a `Location` header pointing to the original URL and increments the click count.

### Delete a link

`DELETE /api/urls/{id}`

Returns `204 No Content` on success.

### Get statistics

`GET /api/stats`

```json
{
  "totalLinks": 4,
  "totalClicks": 12,
  "linksThisMonth": 4,
  "activeLinks": 3
}
```

`activeLinks` counts links that have received at least one click.

### Error format

```json
{
  "status": 400,
  "message": "Please enter a valid HTTP or HTTPS URL.",
  "timestamp": "2026-11-13T12:30:00"
}
```

| Status | Meaning |
| --- | --- |
| `400` | Invalid URL, invalid request body, or invalid custom code |
| `404` | Short link, resource, or saved link not found |
| `409` | Custom short code is already in use |
| `500` | Unexpected server error |

## Validation rules

- URLs may omit the scheme; `https://` is added automatically
- Only HTTP and HTTPS destinations are accepted
- URLs must be 2048 characters or fewer
- Custom codes must be 3-30 characters and match `[A-Za-z0-9_-]{3,30}`
- Reserved codes such as `api`, `static`, `admin`, and `favicon` are rejected
- Custom codes are unique and compared case-sensitively

## Project layout

```text
src/main/java/com/shrinkr
  controller/    REST API and redirect endpoints
  dto/           Request, response, stats, and error records
  entity/        JPA URL mapping entity
  exception/     Domain exceptions and global error handling
  repository/    Spring Data JPA repository
  service/       URL creation, validation, redirect, and statistics logic
  util/          URL normalization and safety checks
src/main/resources/static
  index.html     Dashboard markup
  css/styles.css Responsive styling
  js/app.js      Frontend API integration and interactions
src/test          Spring Boot integration tests
```

## Notes

- Authentication is intentionally out of scope.
- Locally, the frontend and API are served from the same Spring Boot application.
- Set `APP_BASE_URL` when deploying behind a proxy or on a custom domain so generated short links use the correct public address.

## Deploying to Vercel

Vercel hosts static files only; it cannot run the Spring Boot JVM application. Deploy the two pieces separately:

1. **Backend (Spring Boot + MySQL)** — deploy `Dockerfile` to a container host such as Render (the existing `APP_BASE_URL=https://shrinkr-j5mu.onrender.com` points there) and provision a MySQL database. Set `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, and `APP_BASE_URL` in that host's environment.
2. **Frontend (static dashboard)** — import this repo into Vercel. `vercel.json` publishes `src/main/resources/static` (entry point `src/main/resources/static/index.html`, plus `css/styles.css`, `js/app.js`, and `favicon.svg`) and proxies `/api/*` and short-code paths to the backend URL in its `rewrites`. `index.html` sets `window.SHRINKR_API_BASE` so the browser calls the backend directly; update it and the `destination` host in `vercel.json` if the backend is deployed elsewhere.

To make short links use the Vercel domain or a custom domain attached to Vercel, set `APP_BASE_URL` on the backend to that domain (for example `https://your-project.vercel.app`); Vercel's rewrite forwards `/{shortCode}` to the backend's redirect endpoint. For direct browser API calls from a custom domain, set `APP_CORS_ALLOWED_ORIGINS` on the backend to include that domain (`https://*.vercel.app` is allowed by default).
