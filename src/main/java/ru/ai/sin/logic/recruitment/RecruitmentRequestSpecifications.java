package ru.ai.sin.logic.recruitment;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.jpa.domain.Specification;
import ru.ai.sin.logic.recruitment.dto.FilterRecruitmentRequestReq;
import ru.ai.sin.models.enums.RecruitmentRequestStatus;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class RecruitmentRequestSpecifications {

    private RecruitmentRequestSpecifications() {
    }

    public static Specification<RecruitmentRequestEnt> forAdmin(RecruitmentRequestStatus status) {
        return (root, query, cb) -> status == null
                ? cb.conjunction()
                : cb.equal(root.get("status"), status);
    }

    public static Specification<RecruitmentRequestEnt> forRecruiter(UUID recruiterId, RecruitmentRequestStatus status) {
        return (root, query, cb) -> {
            if (status == RecruitmentRequestStatus.DELETED) {
                return cb.disjunction();
            }
            var own = cb.equal(root.get("recruiterId"), recruiterId);
            var notDeleted = cb.notEqual(root.get("status"), RecruitmentRequestStatus.DELETED);
            if (status == null) {
                return cb.and(own, notDeleted);
            }
            return cb.and(own, notDeleted, cb.equal(root.get("status"), status));
        };
    }

    public static Specification<RecruitmentRequestEnt> openInWindow(LocalDateTime now) {
        return (root, query, cb) -> cb.and(
                cb.equal(root.get("status"), RecruitmentRequestStatus.OPEN),
                cb.or(cb.isNull(root.get("publishedFrom")), cb.lessThanOrEqualTo(root.get("publishedFrom"), now)),
                cb.or(cb.isNull(root.get("publishedTo")), cb.greaterThanOrEqualTo(root.get("publishedTo"), now))
        );
    }

    public static Specification<RecruitmentRequestEnt> closedRespondedBy(UUID studentId) {
        return (root, query, cb) -> {
            var responses = query.subquery(Integer.class);
            var response = responses.from(RecruitmentResponseEnt.class);
            responses.select(cb.literal(1));
            responses.where(
                    cb.equal(response.get("recruitmentRequestId"), root.get("id")),
                    cb.equal(response.get("studentId"), studentId));
            return cb.and(
                    cb.equal(root.get("status"), RecruitmentRequestStatus.CLOSED),
                    cb.exists(responses));
        };
    }

    public static Specification<RecruitmentRequestEnt> matchNone() {
        return (root, query, cb) -> cb.disjunction();
    }

    public static Specification<RecruitmentRequestEnt> matchesFilter(FilterRecruitmentRequestReq req) {
        return (root, query, cb) -> {
            if (req == null) {
                return cb.conjunction();
            }
            List<Predicate> predicates = new ArrayList<>();
            if (req.specialityIds() != null && !req.specialityIds().isEmpty()) {
                var specialities = query.subquery(Integer.class);
                var link = specialities.from(RecruitmentRequestSpecialityEnt.class);
                specialities.select(cb.literal(1));
                specialities.where(
                        cb.equal(link.get("recruitmentRequestId"), root.get("id")),
                        link.get("specialityId").in(req.specialityIds()));
                predicates.add(cb.exists(specialities));
            }
            if (req.cityIds() != null && !req.cityIds().isEmpty()) {
                var cities = query.subquery(Integer.class);
                var link = cities.from(RecruitmentRequestCityEnt.class);
                cities.select(cb.literal(1));
                cities.where(
                        cb.equal(link.get("recruitmentRequestId"), root.get("id")),
                        link.get("cityId").in(req.cityIds()));
                predicates.add(cb.or(cb.isTrue(root.get("cityDoesNotMatter")), cb.exists(cities)));
            }
            if (req.cooperationFormat() != null) {
                predicates.add(cb.equal(root.get("cooperationFormat"), req.cooperationFormat()));
            }
            if (req.paid() != null) {
                predicates.add(cb.equal(root.get("paid"), req.paid()));
            }
            return predicates.isEmpty() ? cb.conjunction() : cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    public static Specification<RecruitmentRequestEnt> studentMatchFirst(Long specialityId, Long cityId) {
        return (root, query, cb) -> {
            if (query != null
                    && query.getResultType() != Long.class
                    && query.getResultType() != long.class) {
                query.orderBy(
                        cb.asc(matchRank(root, query, cb, specialityId, cityId)),
                        cb.desc(root.get("timestamps").get("createdAt")));
            }
            return cb.conjunction();
        };
    }

    private static Expression<Integer> matchRank(
            Root<RecruitmentRequestEnt> root,
            CriteriaQuery<?> query,
            CriteriaBuilder cb,
            Long specialityId,
            Long cityId
    ) {
        if (specialityId == null) {
            return cb.literal(1);
        }
        var specialities = query.subquery(Integer.class);
        var speciality = specialities.from(RecruitmentRequestSpecialityEnt.class);
        specialities.select(cb.literal(1));
        specialities.where(
                cb.equal(speciality.get("recruitmentRequestId"), root.get("id")),
                cb.equal(speciality.get("specialityId"), specialityId));
        Predicate specialityMatches = cb.exists(specialities);

        Predicate cityMatches = cb.isTrue(root.get("cityDoesNotMatter"));
        if (cityId != null) {
            var cities = query.subquery(Integer.class);
            var city = cities.from(RecruitmentRequestCityEnt.class);
            cities.select(cb.literal(1));
            cities.where(
                    cb.equal(city.get("recruitmentRequestId"), root.get("id")),
                    cb.equal(city.get("cityId"), cityId));
            cityMatches = cb.or(cityMatches, cb.exists(cities));
        }
        return cb.<Integer>selectCase()
                .when(cb.and(specialityMatches, cityMatches), 0)
                .otherwise(1);
    }
}
