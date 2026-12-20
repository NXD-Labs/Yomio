package com.code.DayTracker.repositories;

import com.code.DayTracker.models.ContactMessage;
import com.code.DayTracker.models.ContactCategory;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ContactMessageRepository extends JpaRepository<ContactMessage, Long>, JpaSpecificationExecutor<ContactMessage> {
    long countByResolvedAtIsNull();

    @EntityGraph(attributePaths = "user")
    @Query("""
            select message from ContactMessage message
            order by case when message.resolvedAt is null then 0 else 1 end, message.createdAt desc
            """)
    List<ContactMessage> findAllForAdmin(Pageable pageable);

    @Override
    @EntityGraph(attributePaths = "user")
    Page<ContactMessage> findAll(Specification<ContactMessage> specification, Pageable pageable);

    default Page<ContactMessage> searchForAdmin(String query, ContactCategory category, Boolean resolved, Pageable pageable) {
        Specification<ContactMessage> specification = (message, criteria, builder) -> {
            List<Predicate> filters = new ArrayList<>();
            if (category != null) filters.add(builder.equal(message.get("category"), category));
            if (resolved != null) {
                filters.add(resolved ? builder.isNotNull(message.get("resolvedAt")) : builder.isNull(message.get("resolvedAt")));
            }
            if (query != null && !query.isBlank()) {
                var pattern = builder.lower(builder.literal("%" + query.strip()
                        .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"));
                filters.add(builder.or(
                        builder.like(builder.lower(message.get("subject")), pattern, '\\'),
                        builder.like(builder.lower(message.get("message")), pattern, '\\'),
                        builder.like(builder.lower(message.get("user").get("username")), pattern, '\\')));
            }
            if (criteria != null && criteria.getResultType() != Long.class) {
                criteria.orderBy(builder.asc(builder.<Integer>selectCase()
                                .when(builder.isNull(message.get("resolvedAt")), 0).otherwise(1)),
                        builder.desc(message.get("createdAt")), builder.desc(message.get("id")));
            }
            return builder.and(filters.toArray(Predicate[]::new));
        };
        return findAll(specification, pageable);
    }
}
