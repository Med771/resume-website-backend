package ru.ai.sin.logic.student;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.junit.jupiter.api.Test;
import ru.ai.sin.logic.student.version.StudentProfileVersionEnt;
import ru.ai.sin.logic.student.version.StudentProfileVersionStatus;
import ru.ai.sin.logic.user.UserEnt;
import ru.ai.sin.models.enums.AccountStatus;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StudentSpecificationsCatalogTest {

    @Test
    void approvedAccount_includesApprovedStatusOrPublishedVersion() {
        CriteriaBuilder criteria = mock(CriteriaBuilder.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        @SuppressWarnings("unchecked")
        Root<StudentEnt> student = mock(Root.class);
        @SuppressWarnings("unchecked")
        Subquery<Integer> published = mock(Subquery.class);
        @SuppressWarnings("unchecked")
        Subquery<Integer> account = mock(Subquery.class);
        @SuppressWarnings("unchecked")
        Root<StudentProfileVersionEnt> version = mock(Root.class);
        @SuppressWarnings("unchecked")
        Root<UserEnt> user = mock(Root.class);
        when(query.subquery(Integer.class)).thenReturn(published, account);
        when(published.from(StudentProfileVersionEnt.class)).thenReturn(version);
        when(account.from(UserEnt.class)).thenReturn(user);
        @SuppressWarnings("unchecked")
        Path<Object> versionStudentId = mock(Path.class);
        @SuppressWarnings("unchecked")
        Path<Object> studentId = mock(Path.class);
        @SuppressWarnings("unchecked")
        Path<Object> versionStatus = mock(Path.class);
        @SuppressWarnings("unchecked")
        Path<Object> userStudent = mock(Path.class);
        @SuppressWarnings("unchecked")
        Path<Object> accountStatus = mock(Path.class);
        when(version.get("studentId")).thenReturn(versionStudentId);
        when(student.get("id")).thenReturn(studentId);
        when(version.get("status")).thenReturn(versionStatus);
        when(user.get("student")).thenReturn(userStudent);
        when(user.get("accountStatus")).thenReturn(accountStatus);

        Predicate sameStudent = mock(Predicate.class);
        Predicate approvedVersion = mock(Predicate.class);
        Predicate linkedUser = mock(Predicate.class);
        Predicate emailVerifiedPredicate = mock(Predicate.class);
        Predicate approvedStatus = mock(Predicate.class);
        Predicate publishedExists = mock(Predicate.class);
        Predicate accountOrVersion = mock(Predicate.class);
        Predicate visible = mock(Predicate.class);
        when(criteria.equal(versionStudentId, studentId)).thenReturn(sameStudent);
        when(criteria.equal(versionStatus, StudentProfileVersionStatus.APPROVED)).thenReturn(approvedVersion);
        when(criteria.equal(userStudent, student)).thenReturn(linkedUser);
        when(criteria.isTrue(org.mockito.ArgumentMatchers.<Expression<Boolean>>any())).thenReturn(emailVerifiedPredicate);
        when(criteria.equal(accountStatus, AccountStatus.APPROVED)).thenReturn(approvedStatus);
        when(criteria.exists(published)).thenReturn(publishedExists);
        when(criteria.or(approvedStatus, publishedExists)).thenReturn(accountOrVersion);
        when(criteria.exists(account)).thenReturn(visible);

        Predicate result = StudentSpecifications.approvedAccount(student, query, criteria);

        org.assertj.core.api.Assertions.assertThat(result).isSameAs(visible);
        verify(criteria).or(approvedStatus, publishedExists);
        verify(criteria).equal(version.get("status"), StudentProfileVersionStatus.APPROVED);
        verify(published).where(any(Predicate.class), any(Predicate.class));
    }
}
