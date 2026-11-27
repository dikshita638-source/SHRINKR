package com.shrinkr.repository;

import com.shrinkr.entity.UrlMapping;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface UrlMappingRepository extends JpaRepository<UrlMapping, Long> {

    Optional<UrlMapping> findByShortCode(String shortCode);

    boolean existsByShortCode(String shortCode);

    @Query("select coalesce(sum(u.clickCount), 0) from UrlMapping u")
    Long sumClickCount();

    long countByCreatedAtGreaterThanEqual(LocalDateTime start);

    long countByClickCountGreaterThan(long value);

    @Modifying(clearAutomatically = true)
    @Query("update UrlMapping u set u.clickCount = u.clickCount + 1 where u.shortCode = :shortCode")
    int incrementClickCount(@Param("shortCode") String shortCode);
}
