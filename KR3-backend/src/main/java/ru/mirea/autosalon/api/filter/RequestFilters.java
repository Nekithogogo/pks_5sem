package ru.mirea.autosalon.api.filter;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;
import ru.mirea.autosalon.api.domain.RequestPriority;
import ru.mirea.autosalon.api.domain.RequestStatus;
import ru.mirea.autosalon.api.domain.TestDriveRequest;
import ru.mirea.autosalon.api.error.BadRequestException;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class RequestFilters {
    private RequestFilters() {
    }

    public record Filter(
            String q,
            UUID carId,
            RequestStatus status,
            Boolean callback,
            RequestPriority priority,
            String tag,
            String archived,
            Integer durationMin,
            Integer durationMax) {
        public Boolean archivedValue() {
            if (archived == null || archived.equals("false")) return false;
            if (archived.equals("true")) return true;
            if (archived.equals("all")) return null;
            throw new BadRequestException("archived: true, false или all");
        }
    }

    public static Specification<TestDriveRequest> from(Filter filter) {
        Boolean archived = filter.archivedValue();
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (archived != null) predicates.add(cb.equal(root.get("archived"), archived));
            if (filter.carId() != null) predicates.add(cb.equal(root.get("car").get("publicId"), filter.carId()));
            if (filter.status() != null) predicates.add(cb.equal(root.get("status"), filter.status()));
            if (filter.callback() != null) predicates.add(cb.equal(root.get("callbackRequested"), filter.callback()));
            if (filter.priority() != null) predicates.add(cb.equal(root.get("priority"), filter.priority()));
            if (filter.durationMin() != null) predicates.add(cb.ge(root.get("durationMinutes"), filter.durationMin()));
            if (filter.durationMax() != null) predicates.add(cb.le(root.get("durationMinutes"), filter.durationMax()));
            if (filter.tag() != null && !filter.tag().isBlank()) {
                String tag = filter.tag().strip().toLowerCase(Locale.ROOT);
                Subquery<Long> withTag = query.subquery(Long.class);
                Root<TestDriveRequest> tagged = withTag.from(TestDriveRequest.class);
                Join<TestDriveRequest, String> tags = tagged.joinSet("tags");
                withTag.select(tagged.get("id")).where(cb.equal(tagged, root), cb.equal(cb.lower(tags), tag));
                predicates.add(cb.exists(withTag));
            }
            if (filter.q() != null && !filter.q().isBlank()) {
                String pattern = "%" + escapeLike(filter.q().strip().toLowerCase(Locale.ROOT)) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("externalId")), pattern, '\\'),
                        cb.like(cb.lower(root.get("client").get("fullName")), pattern, '\\'),
                        cb.like(cb.lower(root.get("client").get("phone")), pattern, '\\'),
                        cb.like(cb.lower(root.get("car").get("brand")), pattern, '\\'),
                        cb.like(cb.lower(root.get("car").get("model")), pattern, '\\'),
                        cb.like(cb.lower(root.get("car").get("vin")), pattern, '\\')));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
