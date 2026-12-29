# SHRINKR

A frontend-only URL shortener with a responsive mint, white, and coral interface. Create short links, optionally choose a custom code, track clicks, review statistics, and manage saved links from a single dashboard. No backend, API, or database is required.

## Tech stack

- Vanilla HTML, CSS, and JavaScript
- Browser LocalStorage for persistence
- Static hosting (Vercel)

## Features

- Shorten any HTTP or HTTPS URL
- Optional custom short codes with validation and duplicate detection
- Automatic 7-character short code generation
- Local click tracking on every redirect
- Dashboard statistics: total links, total clicks, links added this month, and active links
- Saved links list with copy, open, and delete actions
- Responsive layout for desktop and mobile
- Success, error, toast, and confirmation dialog states

## Quick start

Serve the project directory with any static file server, for example:

```powershell
npx serve .
```

Open the printed URL (for example [http://localhost:3000](http://localhost:3000)). All links are saved in this browser's LocalStorage under `shrinkr.links`.

## Validation rules

- URLs may omit the scheme; `https://` is added automatically
- Only HTTP and HTTPS destinations are accepted
- URLs must be 2048 characters or fewer
- Custom codes must be 3-30 characters and match `[A-Za-z0-9_-]{3,30}`
- Reserved codes such as `api`, `static`, `admin`, and `favicon` are rejected
- Custom codes are unique and compared case-sensitively

## How redirects work

Short links use the site's own domain, for example `https://your-project.vercel.app/aB3xK9q`. `vercel.json` rewrites unknown paths to `index.html`, and `js/app.js` looks up the code in LocalStorage, increments its click count, and redirects to the original URL.

Because data lives in browser LocalStorage, saved links and click counts are private to the browser/device that created them, and a short link can only be resolved in that same browser.

## Project layout

```text
index.html       Dashboard markup and entry point
css/styles.css   Responsive styling
js/app.js        LocalStorage storage, routing, and dashboard logic
favicon.svg      Site icon
vercel.json      Vercel static routing for short-link paths
```

## Deploying to Vercel

Import the repository into Vercel with the default static settings; no build command, environment variables, or database are needed. `vercel.json` rewrites short-code paths to `index.html` while serving `css/`, `js/`, and `favicon.svg` directly. A custom domain attached to the Vercel project works automatically.
