package com.shrinkr.controller;

import com.shrinkr.dto.CreateUrlRequest;
import com.shrinkr.dto.StatsResponse;
import com.shrinkr.dto.UrlResponse;
import com.shrinkr.entity.UrlMapping;
import com.shrinkr.service.UrlService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

@RestController
@RequestMapping("/api")
public class UrlController {

    private final UrlService urlService;
    private final String configuredBaseUrl;

    public UrlController(UrlService urlService,
                         @Value("${app.base-url:}") String configuredBaseUrl) {
        this.urlService = urlService;
        this.configuredBaseUrl = configuredBaseUrl;
    }

    @PostMapping("/urls")
    public ResponseEntity<UrlResponse> createLink(@Valid @RequestBody CreateUrlRequest request,
                                                  HttpServletRequest servletRequest) {
        UrlMapping mapping = urlService.createLink(request.originalUrl(), request.customCode());
        String baseUrl = resolveBaseUrl(servletRequest);
        return ResponseEntity.status(HttpStatus.CREATED).body(UrlResponse.from(mapping, baseUrl));
    }

    @GetMapping("/urls")
    public List<UrlResponse> getLinks(HttpServletRequest servletRequest) {
        String baseUrl = resolveBaseUrl(servletRequest);
        return urlService.getAllLinks().stream()
                .map(mapping -> UrlResponse.from(mapping, baseUrl))
                .toList();
    }

    @DeleteMapping("/urls/{id}")
    public ResponseEntity<Void> deleteLink(@PathVariable Long id) {
        urlService.deleteLink(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/stats")
    public StatsResponse getStats() {
        return urlService.getStats();
    }

    private String resolveBaseUrl(HttpServletRequest request) {
        if (StringUtils.hasText(configuredBaseUrl)) {
            return configuredBaseUrl.replaceAll("/+$", "");
        }
        return ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
    }
}
