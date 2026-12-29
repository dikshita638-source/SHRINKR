(() => {
    const STORAGE_KEY = "shrinkr.links";
    const MAX_URL_LENGTH = 2048;
    const SHORT_CODE_LENGTH = 7;
    const MAX_GENERATION_ATTEMPTS = 10;
    const ALPHABET = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
    const customCodePattern = /^[A-Za-z0-9_-]{3,30}$/;
    const reservedCodes = new Set([
        "api", "css", "js", "assets", "static", "images", "error", "index",
        "favicon", "robots", "sitemap", "stats", "links", "dashboard", "admin",
        "login", "signup", "shrinkr", "url", "urls"
    ]);

    const els = {
        form: document.getElementById("shorten-form"),
        urlInput: document.getElementById("url-input"),
        urlField: document.getElementById("url-field"),
        customToggle: document.getElementById("custom-toggle"),
        customRow: document.getElementById("custom-code-row"),
        customInput: document.getElementById("custom-code-input"),
        shortDomainLabel: document.getElementById("short-domain-label"),
        formMessage: document.getElementById("form-message"),
        shortenButton: document.getElementById("shorten-button"),
        buttonLabel: document.querySelector("#shorten-button .btn-label"),
        resultCard: document.getElementById("result-card"),
        resultOriginal: document.getElementById("result-original"),
        resultShort: document.getElementById("result-short"),
        resultCopy: document.getElementById("result-copy"),
        statTotalLinks: document.getElementById("stat-total-links"),
        statTotalClicks: document.getElementById("stat-total-clicks"),
        statMonthLinks: document.getElementById("stat-month-links"),
        statActiveLinks: document.getElementById("stat-active-links"),
        linksList: document.getElementById("links-list"),
        linksCount: document.getElementById("links-count"),
        emptyState: document.getElementById("empty-state"),
        refreshButton: document.getElementById("refresh-button"),
        toast: document.getElementById("toast"),
        toastText: document.getElementById("toast-text"),
        deleteDialog: document.getElementById("delete-dialog"),
        deleteLinkLabel: document.getElementById("delete-link-label"),
        confirmDelete: document.getElementById("confirm-delete")
    };

    const numberFormat = new Intl.NumberFormat("en-US");

    let links = [];
    let pendingDelete = null;
    let toastTimer = null;

    function shortUrlFor(code) {
        return `${window.location.origin}/${code}`;
    }

    function readLinks() {
        try {
            const stored = JSON.parse(window.localStorage.getItem(STORAGE_KEY) || "[]");
            if (!Array.isArray(stored)) {
                return [];
            }
            return stored
                .filter((item) => item && typeof item.shortCode === "string" && typeof item.originalUrl === "string")
                .map((item) => ({
                    id: Number(item.id) || Date.now(),
                    originalUrl: item.originalUrl,
                    shortCode: item.shortCode,
                    clickCount: Math.max(0, Number(item.clickCount) || 0),
                    createdAt: item.createdAt || new Date().toISOString()
                }))
                .sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt) || b.id - a.id);
        } catch (error) {
            return [];
        }
    }

    function saveLinks() {
        try {
            window.localStorage.setItem(STORAGE_KEY, JSON.stringify(links));
            return true;
        } catch (error) {
            return false;
        }
    }

    function setFormMessage(message, type) {
        if (!message) {
            els.formMessage.textContent = "";
            els.formMessage.className = "form-message";
            return;
        }

        els.formMessage.textContent = message;
        els.formMessage.className = `form-message is-visible is-${type}`;
    }

    function setInvalid(isInvalid) {
        els.urlField.classList.toggle("is-invalid", isInvalid);
        els.urlInput.setAttribute("aria-invalid", isInvalid ? "true" : "false");
    }

    function setLoading(isLoading) {
        els.shortenButton.disabled = isLoading;
        els.shortenButton.classList.toggle("is-loading", isLoading);
        els.buttonLabel.textContent = isLoading ? "Shortening..." : "Shorten";
    }

    function setRefreshLoading(isLoading) {
        els.refreshButton.disabled = isLoading;
        els.refreshButton.classList.toggle("is-loading", isLoading);
    }

    function validateUrl(rawValue) {
        const value = rawValue.trim();

        if (!value) {
            return "Please enter a URL to shorten.";
        }

        if (value.length > MAX_URL_LENGTH || (value.includes("://") ? value : `https://${value}`).length > MAX_URL_LENGTH) {
            return "The URL is too long. Keep it under 2048 characters.";
        }

        if (/\s/.test(value)) {
            return "The URL cannot contain spaces. Please check it and try again.";
        }

        const schemeMatch = value.match(/^([A-Za-z][A-Za-z0-9+.-]*):\/\//);
        if (schemeMatch && !["http", "https"].includes(schemeMatch[1].toLowerCase())) {
            return "Only http:// and https:// links can be shortened.";
        }

        try {
            const candidate = schemeMatch ? value : `https://${value}`;
            const parsed = new URL(candidate);

            if (!["http:", "https:"].includes(parsed.protocol) || !parsed.hostname) {
                return "That doesn't look like a valid URL. Please check it and try again.";
            }
        } catch (error) {
            return "That doesn't look like a valid URL. Please check it and try again.";
        }

        return "";
    }

    function normalizeCustomCode(code) {
        if (!customCodePattern.test(code)) {
            throw new Error("Custom short codes must be 3-30 characters and use only letters, numbers, hyphens or underscores.");
        }
        if (reservedCodes.has(code.toLowerCase())) {
            throw new Error("That custom short code is reserved. Please choose another one.");
        }
        if (links.some((link) => link.shortCode === code)) {
            throw new Error(`The custom short code "${code}" is already taken. Try another one.`);
        }
        return code;
    }

    function generateCode() {
        for (let attempt = 0; attempt < MAX_GENERATION_ATTEMPTS; attempt++) {
            let code = "";
            if (window.crypto && window.crypto.getRandomValues) {
                const random = new Uint32Array(SHORT_CODE_LENGTH);
                window.crypto.getRandomValues(random);
                for (let index = 0; index < SHORT_CODE_LENGTH; index++) {
                    code += ALPHABET[random[index] % ALPHABET.length];
                }
            } else {
                for (let index = 0; index < SHORT_CODE_LENGTH; index++) {
                    code += ALPHABET[Math.floor(Math.random() * ALPHABET.length)];
                }
            }

            if (!reservedCodes.has(code.toLowerCase()) && !links.some((link) => link.shortCode === code)) {
                return code;
            }
        }
        throw new Error("We couldn't generate a unique short code. Please try again.");
    }

    function createLink(originalUrl, customCode) {
        const code = customCode ? normalizeCustomCode(customCode) : generateCode();
        const createdAt = new Date().toISOString();
        let id = Date.now();
        while (links.some((link) => link.id === id)) {
            id += 1;
        }

        const entry = {
            id,
            originalUrl,
            shortCode: code,
            clickCount: 0,
            createdAt
        };
        const previous = links;
        links = [entry, ...links];

        if (!saveLinks()) {
            links = previous;
            throw new Error("Couldn't save the link locally. Check your browser storage settings.");
        }

        return { ...entry, shortUrl: shortUrlFor(entry.shortCode) };
    }

    function computeStats() {
        const now = new Date();
        const startOfMonth = new Date(now.getFullYear(), now.getMonth(), 1);
        return {
            totalLinks: links.length,
            totalClicks: links.reduce((sum, link) => sum + link.clickCount, 0),
            linksThisMonth: links.filter((link) => new Date(link.createdAt) >= startOfMonth).length,
            activeLinks: links.filter((link) => link.clickCount > 0).length
        };
    }

    function showResult(link) {
        els.resultOriginal.textContent = link.originalUrl;
        els.resultOriginal.title = link.originalUrl;
        els.resultShort.textContent = link.shortUrl;
        els.resultShort.href = link.shortUrl;
        els.resultCard.hidden = false;
    }

    function hideResult() {
        els.resultCard.hidden = true;
    }

    function renderStats(stats) {
        els.statTotalLinks.textContent = numberFormat.format(stats.totalLinks);
        els.statTotalClicks.textContent = numberFormat.format(stats.totalClicks);
        els.statMonthLinks.textContent = numberFormat.format(stats.linksThisMonth);
        els.statActiveLinks.textContent = numberFormat.format(stats.activeLinks);
    }

    function renderLinks() {
        els.linksList.innerHTML = "";
        els.linksCount.textContent = String(links.length);

        if (links.length === 0) {
            els.emptyState.hidden = false;
            return;
        }

        els.emptyState.hidden = true;
        const fragment = document.createDocumentFragment();
        links.forEach((link) => {
            fragment.appendChild(createLinkRow(link));
        });
        els.linksList.appendChild(fragment);
    }

    function createLinkRow(link) {
        const row = document.createElement("article");
        row.className = "link-row";
        row.dataset.linkId = String(link.id);
        row.innerHTML = `
            <span class="link-avatar" aria-hidden="true">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round">
                    <path d="M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71"></path>
                    <path d="M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71"></path>
                </svg>
            </span>
            <div class="link-main">
                <p class="link-original"></p>
                <div class="link-sub">
                    <a class="link-short" target="_blank" rel="noopener"></a>
                    <span class="click-chip">
                        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                            <path d="M9 11 3 5v14l6-6"></path>
                            <path d="M21 12 9 5v14l12-7Z"></path>
                        </svg>
                        <span class="click-text"></span>
                    </span>
                </div>
            </div>
            <div class="link-actions">
                <button class="btn copy-link" type="button">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                        <rect x="9" y="9" width="12" height="12" rx="2"></rect>
                        <path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1"></path>
                    </svg>
                    <span>Copy</span>
                </button>
                <button class="icon-button delete-link" type="button">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                        <path d="M3 6h18M8 6V4a1 1 0 0 1 1-1h6a1 1 0 0 1 1 1v2M19 6l-1 14a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2L5 6"></path>
                        <path d="M10 11v6M14 11v6"></path>
                    </svg>
                </button>
            </div>
        `;

        const original = row.querySelector(".link-original");
        original.textContent = link.originalUrl;
        original.title = link.originalUrl;

        const shortLink = row.querySelector(".link-short");
        shortLink.textContent = shortUrlFor(link.shortCode);
        shortLink.href = shortLink.textContent;
        shortLink.title = shortLink.textContent;

        const clicks = Number(link.clickCount) || 0;
        row.querySelector(".click-text").textContent = `${numberFormat.format(clicks)} ${clicks === 1 ? "click" : "clicks"}`;

        const copyButton = row.querySelector(".copy-link");
        copyButton.addEventListener("click", () => {
            copyToClipboard(shortUrlFor(link.shortCode), copyButton);
        });

        const deleteButton = row.querySelector(".delete-link");
        deleteButton.setAttribute("aria-label", `Delete short link ${link.shortCode}`);
        deleteButton.addEventListener("click", () => {
            openDeleteDialog(link);
        });

        return row;
    }

    function loadDashboard() {
        links = readLinks();
        renderLinks();
        renderStats(computeStats());
    }

    function resolveRedirect() {
        const match = window.location.pathname.match(/^\/([A-Za-z0-9_-]{3,30})\/?$/);
        if (!match || reservedCodes.has(match[1].toLowerCase())) {
            return false;
        }

        const code = match[1];
        const link = links.find((item) => item.shortCode === code);
        if (!link) {
            showToast("This short link doesn't exist in this browser.");
            window.history.replaceState({}, "", "/");
            return false;
        }

        link.clickCount += 1;
        saveLinks();
        window.location.replace(link.originalUrl);
        return true;
    }

    async function copyToClipboard(text, button) {
        try {
            await writeClipboard(text);
            showToast("Short link copied to clipboard.");

            if (button) {
                const label = button.querySelector("span");
                if (label) {
                    const originalLabel = label.textContent;
                    label.textContent = "Copied";
                    window.setTimeout(() => {
                        label.textContent = originalLabel;
                    }, 1400);
                }
            }
        } catch (error) {
            showToast("Couldn't copy automatically. Please select the link and copy it.");
        }
    }

    async function writeClipboard(text) {
        if (navigator.clipboard && window.isSecureContext) {
            return navigator.clipboard.writeText(text);
        }

        const textarea = document.createElement("textarea");
        textarea.value = text;
        textarea.setAttribute("readonly", "");
        textarea.style.position = "fixed";
        textarea.style.opacity = "0";
        document.body.appendChild(textarea);
        textarea.select();

        const copied = document.execCommand("copy");
        document.body.removeChild(textarea);

        if (!copied) {
            throw new Error("Clipboard unavailable");
        }
    }

    function showToast(message) {
        window.clearTimeout(toastTimer);
        els.toastText.textContent = message;
        els.toast.hidden = false;

        toastTimer = window.setTimeout(() => {
            els.toast.hidden = true;
        }, 2800);
    }

    function openDeleteDialog(link) {
        pendingDelete = link;
        els.deleteLinkLabel.textContent = shortUrlFor(link.shortCode);

        if (typeof els.deleteDialog.showModal === "function") {
            els.deleteDialog.returnValue = "";
            els.deleteDialog.showModal();
            return;
        }

        if (window.confirm(`Delete ${shortUrlFor(link.shortCode)}? This can't be undone.`)) {
            deleteLink(link);
        } else {
            pendingDelete = null;
        }
    }

    function deleteLink(link) {
        const previous = links;
        links = links.filter((item) => item.id !== link.id);

        if (!saveLinks()) {
            links = previous;
            showToast("Couldn't delete locally. Check your browser storage settings.");
            return;
        }

        if (els.resultShort.textContent === shortUrlFor(link.shortCode)) {
            hideResult();
        }

        showToast("Link deleted.");
        loadDashboard();
    }

    els.form.addEventListener("submit", (event) => {
        event.preventDefault();

        const originalUrl = els.urlInput.value.trim();
        const customCodeOpen = els.customToggle.getAttribute("aria-expanded") === "true";
        const customCode = customCodeOpen ? els.customInput.value.trim() : "";
        const urlError = validateUrl(originalUrl);

        if (urlError) {
            setFormMessage(urlError, "error");
            setInvalid(true);
            els.urlInput.focus();
            return;
        }

        if (customCode && !customCodePattern.test(customCode)) {
            setFormMessage("Custom short codes must be 3-30 characters and use only letters, numbers, hyphens or underscores.", "error");
            setInvalid(false);
            els.customInput.focus();
            return;
        }

        setInvalid(false);
        setFormMessage("", "");
        setLoading(true);

        try {
            const createdLink = createLink(originalUrl, customCode || "");
            showResult(createdLink);
            setFormMessage("Link shortened successfully. Your new link is ready below.", "success");
            els.urlInput.value = "";
            els.customInput.value = "";
            els.urlInput.focus();
            showToast("Short link created.");
            loadDashboard();
        } catch (error) {
            setFormMessage(error.message, "error");
        } finally {
            setLoading(false);
        }
    });

    els.urlInput.addEventListener("input", () => {
        if (els.urlField.classList.contains("is-invalid")) {
            setInvalid(false);
            setFormMessage("", "");
        }
    });

    els.customToggle.addEventListener("click", () => {
        const isOpen = els.customToggle.getAttribute("aria-expanded") === "true";
        els.customToggle.setAttribute("aria-expanded", isOpen ? "false" : "true");
        els.customRow.hidden = isOpen;

        if (!isOpen) {
            window.requestAnimationFrame(() => {
                els.customInput.focus();
            });
        }
    });

    els.customInput.addEventListener("input", () => {
        els.customInput.value = els.customInput.value.replace(/[^A-Za-z0-9_-]/g, "");
    });

    els.resultCopy.addEventListener("click", () => {
        const shortUrl = els.resultShort.textContent;
        if (shortUrl) {
            copyToClipboard(shortUrl, els.resultCopy);
        }
    });

    els.refreshButton.addEventListener("click", () => {
        setRefreshLoading(true);
        loadDashboard();
        setRefreshLoading(false);
    });

    els.deleteDialog.addEventListener("close", () => {
        if (els.deleteDialog.returnValue !== "confirm" || !pendingDelete) {
            pendingDelete = null;
            return;
        }

        const link = pendingDelete;
        pendingDelete = null;
        deleteLink(link);
    });

    els.shortDomainLabel.textContent = `${window.location.host}/`;

    loadDashboard();
    resolveRedirect();
})();
