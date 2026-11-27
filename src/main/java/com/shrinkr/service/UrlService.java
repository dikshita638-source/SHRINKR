package com.shrinkr.service;

import com.shrinkr.dto.StatsResponse;
import com.shrinkr.entity.UrlMapping;
import com.shrinkr.exception.DuplicateShortCodeException;
import com.shrinkr.exception.InvalidUrlException;
import com.shrinkr.exception.ShortLinkNotFoundException;
import com.shrinkr.repository.UrlMappingRepository;
import com.shrinkr.util.UrlUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class UrlService {

    private static final int SHORT_CODE_LENGTH = 7;
    private static final int MAX_GENERATION_ATTEMPTS = 10;
    private static final char[] ALPHABET =
            "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ".toCharArray();
    private static final Pattern CUSTOM_CODE_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{3,30}$");
    private static final Set<String> RESERVED_CODES = Set.of(
            "api", "css", "js", "assets", "static", "images", "error", "index",
            "favicon", "robots", "sitemap", "stats", "links", "dashboard", "admin",
            "login", "signup", "shrinkr", "url", "urls"
    );

    private final UrlMappingRepository repository;
    private final SecureRandom random = new SecureRandom();

    public UrlService(UrlMappingRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public UrlMapping createLink(String originalUrl, String customCode) {
        String normalizedUrl = UrlUtils.normalizeHttpUrl(originalUrl);
        String requestedCode = normalizeCustomCode(customCode);

        if (requestedCode != null) {
            validateCustomCode(requestedCode);
            if (repository.existsByShortCode(requestedCode)) {
                throw new DuplicateShortCodeException(
                        "The custom short code \"" + requestedCode + "\" is already taken. Try another one."
                );
            }
            return saveLink(normalizedUrl, requestedCode, true);
        }

        for (int attempt = 0; attempt < MAX_GENERATION_ATTEMPTS; attempt++) {
            String generatedCode = generateCode();
            if (!isReserved(generatedCode) && !repository.existsByShortCode(generatedCode)) {
                return saveLink(normalizedUrl, generatedCode, false);
            }
        }

        throw new IllegalStateException("We couldn't generate a unique short code. Please try again.");
    }

    @Transactional(readOnly = true)
    public List<UrlMapping> getAllLinks() {
        return repository.findAll(Sort.by(Sort.Direction.DESC, "createdAt"));
    }

    @Transactional(readOnly = true)
    public StatsResponse getStats() {
        LocalDateTime startOfMonth = LocalDate.now().withDayOfMonth(1).atStartOfDay();

        long totalLinks = repository.count();
        long totalClicks = repository.sumClickCount();
        long linksThisMonth = repository.countByCreatedAtGreaterThanEqual(startOfMonth);
        long activeLinks = repository.countByClickCountGreaterThan(0L);

        return new StatsResponse(totalLinks, totalClicks, linksThisMonth, activeLinks);
    }

    @Transactional
    public void deleteLink(Long id) {
        UrlMapping mapping = repository.findById(id)
                .orElseThrow(() -> new ShortLinkNotFoundException("That link does not exist or has already been deleted."));
        repository.delete(mapping);
    }

    @Transactional
    public String resolveAndIncrement(String shortCode) {
        if (shortCode == null || shortCode.isBlank()) {
            throw new ShortLinkNotFoundException("This short link does not exist.");
        }

        UrlMapping mapping = repository.findByShortCode(shortCode)
                .orElseThrow(() -> new ShortLinkNotFoundException("This short link does not exist."));

        if (!UrlUtils.isSafeHttpUrl(mapping.getOriginalUrl())) {
            throw new InvalidUrlException("This link points to an unsupported destination.");
        }

        repository.incrementClickCount(shortCode);
        return mapping.getOriginalUrl();
    }

    private UrlMapping saveLink(String originalUrl, String shortCode, boolean customCode) {
        try {
            return repository.saveAndFlush(new UrlMapping(originalUrl, shortCode));
        } catch (DataIntegrityViolationException exception) {
            if (customCode) {
                throw new DuplicateShortCodeException(
                        "The custom short code \"" + shortCode + "\" is already taken. Try another one."
                );
            }
            throw new IllegalStateException("We couldn't generate a unique short code. Please try again.");
        }
    }

    private String normalizeCustomCode(String customCode) {
        if (customCode == null || customCode.isBlank()) {
            return null;
        }
        return customCode.trim();
    }

    private void validateCustomCode(String code) {
        if (!CUSTOM_CODE_PATTERN.matcher(code).matches()) {
            throw new InvalidUrlException(
                    "Custom short codes must be 3-30 characters and use only letters, numbers, hyphens or underscores."
            );
        }
        if (isReserved(code)) {
            throw new InvalidUrlException("That custom short code is reserved. Please choose another one.");
        }
    }

    private boolean isReserved(String code) {
        return RESERVED_CODES.contains(code.toLowerCase(Locale.ROOT));
    }

    private String generateCode() {
        StringBuilder builder = new StringBuilder(SHORT_CODE_LENGTH);
        for (int index = 0; index < SHORT_CODE_LENGTH; index++) {
            builder.append(ALPHABET[random.nextInt(ALPHABET.length)]);
        }
        return builder.toString();
    }
}
