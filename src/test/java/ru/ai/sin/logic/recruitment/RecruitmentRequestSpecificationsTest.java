package ru.ai.sin.logic.recruitment;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.junit.jupiter.api.Test;
import ru.ai.sin.logic.recruitment.dto.FilterRecruitmentRequestReq;
import ru.ai.sin.models.enums.CooperationFormat;
import ru.ai.sin.models.enums.RecruitmentRequestStatus;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RecruitmentRequestSpecificationsTest {

    @Test
    void matchesFilter_emptyParams_doNotNarrow() {
        CriteriaBuilder criteria = mock(CriteriaBuilder.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        @SuppressWarnings("unchecked")
        Root<RecruitmentRequestEnt> root = mock(Root.class);
        Predicate all = mock(Predicate.class);
        when(criteria.conjunction()).thenReturn(all);

        Predicate result = RecruitmentRequestSpecifications.matchesFilter(
                new FilterRecruitmentRequestReq(null, List.of(), List.of(), null, null))
                .toPredicate(root, query, criteria);

        assertThat(result).isSameAs(all);
        verify(query, never()).subquery(Integer.class);
    }

    @Test
    void matchesFilter_specialityCityFormatAndPaid() {
        CriteriaBuilder criteria = mock(CriteriaBuilder.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        @SuppressWarnings("unchecked")
        Root<RecruitmentRequestEnt> root = mock(Root.class);
        @SuppressWarnings("unchecked")
        Subquery<Integer> specialities = mock(Subquery.class);
        @SuppressWarnings("unchecked")
        Subquery<Integer> cities = mock(Subquery.class);
        @SuppressWarnings("unchecked")
        Root<RecruitmentRequestSpecialityEnt> speciality = mock(Root.class);
        @SuppressWarnings("unchecked")
        Root<RecruitmentRequestCityEnt> city = mock(Root.class);
        when(query.subquery(Integer.class)).thenReturn(specialities, cities);
        when(specialities.from(RecruitmentRequestSpecialityEnt.class)).thenReturn(speciality);
        when(cities.from(RecruitmentRequestCityEnt.class)).thenReturn(city);
        when(root.get(any(String.class))).thenAnswer(invocation -> mock(Path.class));
        when(speciality.get(any(String.class))).thenAnswer(invocation -> mock(Path.class));
        when(city.get(any(String.class))).thenAnswer(invocation -> mock(Path.class));
        Predicate kept = mock(Predicate.class);
        when(criteria.literal(1)).thenReturn(mock(Expression.class));
        when(criteria.equal(any(), any())).thenReturn(mock(Predicate.class));
        when(criteria.exists(any())).thenReturn(mock(Predicate.class));
        when(criteria.isTrue(any())).thenReturn(mock(Predicate.class));
        when(criteria.or(any(), any())).thenReturn(mock(Predicate.class));
        when(criteria.and(any(Predicate[].class))).thenReturn(kept);

        Predicate result = RecruitmentRequestSpecifications.matchesFilter(new FilterRecruitmentRequestReq(
                RecruitmentRequestStatus.OPEN,
                List.of(3L),
                List.of(7L),
                CooperationFormat.INTERNSHIP,
                true)).toPredicate(root, query, criteria);

        assertThat(result).isSameAs(kept);
        verify(criteria).isTrue(any());
        verify(criteria).equal(any(), org.mockito.ArgumentMatchers.eq(CooperationFormat.INTERNSHIP));
        verify(criteria).equal(any(), org.mockito.ArgumentMatchers.eq(true));
    }

    @Test
    void studentMatchFirst_ordersMatchingRequestsAhead() {
        CriteriaBuilder criteria = mock(CriteriaBuilder.class);
        CriteriaQuery<RecruitmentRequestEnt> query = mock(CriteriaQuery.class);
        @SuppressWarnings("unchecked")
        Root<RecruitmentRequestEnt> root = mock(Root.class);
        when(query.getResultType()).thenReturn(RecruitmentRequestEnt.class);
        when(root.get(any(String.class))).thenAnswer(invocation -> mock(Path.class));
        @SuppressWarnings("unchecked")
        Subquery<Integer> specialities = mock(Subquery.class);
        @SuppressWarnings("unchecked")
        Subquery<Integer> cities = mock(Subquery.class);
        @SuppressWarnings("unchecked")
        Root<RecruitmentRequestSpecialityEnt> speciality = mock(Root.class);
        @SuppressWarnings("unchecked")
        Root<RecruitmentRequestCityEnt> city = mock(Root.class);
        when(query.subquery(Integer.class)).thenReturn(specialities, cities);
        when(specialities.from(RecruitmentRequestSpecialityEnt.class)).thenReturn(speciality);
        when(cities.from(RecruitmentRequestCityEnt.class)).thenReturn(city);
        when(speciality.get(any(String.class))).thenAnswer(invocation -> mock(Path.class));
        when(city.get(any(String.class))).thenAnswer(invocation -> mock(Path.class));
        when(criteria.literal(1)).thenReturn(mock(Expression.class));
        when(criteria.equal(any(), any())).thenReturn(mock(Predicate.class));
        when(criteria.exists(any())).thenReturn(mock(Predicate.class));
        when(criteria.isTrue(any())).thenReturn(mock(Predicate.class));
        when(criteria.or(any(), any())).thenReturn(mock(Predicate.class));
        when(criteria.and(any(), any())).thenReturn(mock(Predicate.class));
        @SuppressWarnings("unchecked")
        CriteriaBuilder.Case<Integer> rank = mock(CriteriaBuilder.Case.class);
        when(criteria.<Integer>selectCase()).thenReturn(rank);
        when(rank.when(any(), org.mockito.ArgumentMatchers.eq(0))).thenReturn(rank);
        when(rank.otherwise(1)).thenReturn(mock(Expression.class));
        when(criteria.conjunction()).thenReturn(mock(Predicate.class));

        RecruitmentRequestSpecifications.studentMatchFirst(3L, 7L).toPredicate(root, query, criteria);

        verify(criteria).isTrue(any());
        verify(criteria).selectCase();
        verify(query).orderBy(any(), any());
    }
}
