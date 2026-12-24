package ru.ai.sin.logic.account;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.ai.sin.exception.models.BadRequestException;
import ru.ai.sin.logic.recruiter.RecruiterEnt;
import ru.ai.sin.logic.recruiter.RecruiterRepo;
import ru.ai.sin.logic.student.StudentEnt;
import ru.ai.sin.logic.student.StudentRepo;
import ru.ai.sin.logic.user.UserEnt;
import ru.ai.sin.logic.user.UserRepo;
import ru.ai.sin.models.embeddables.UserInformation;
import ru.ai.sin.models.enums.AccountStatus;
import ru.ai.sin.models.enums.RoleEnum;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AccountEmailService {

    private static final List<RoleEnum> FRONTEND_ROLES = List.of(RoleEnum.STUDENT, RoleEnum.RECRUITER);

    private final UserRepo userRepo;
    private final StudentRepo studentRepo;
    private final RecruiterRepo recruiterRepo;

    @Transactional(readOnly = true)
    public boolean taken(String email) {
        return holders(email).stream().anyMatch(user -> !replaceable(user));
    }

    @Transactional
    public void releaseReplaceable(String email) {
        for (UserEnt user : holders(email)) {
            if (replaceable(user)) {
                deleteAccount(user);
            }
        }
        userRepo.flush();
        studentRepo.flush();
        recruiterRepo.flush();
    }

    @Transactional(readOnly = true)
    public void requireFree(String email, UUID currentUserId) {
        boolean foreign = holders(email).stream()
                .anyMatch(other -> currentUserId == null || !currentUserId.equals(other.getId()));
        if (foreign) {
            throw new BadRequestException("Пользователь с такой почтой уже зарегистрирован");
        }
    }

    public void syncCardFromUser(UserEnt user, String email) {
        if (user.getStudent() != null) {
            setStudentEmail(user.getStudent(), email);
        }
        if (user.getRecruiter() != null) {
            setRecruiterEmail(user.getRecruiter(), email);
        }
    }

    @Transactional
    public void syncStudentEmail(UUID studentId, String email) {
        if (studentId == null || email == null || email.isBlank()) {
            return;
        }
        String normalized = normalize(email);
        userRepo.findByStudent_Id(studentId).ifPresent(user -> applyAccountEmail(user, normalized));
        studentRepo.findById(studentId).ifPresent(student -> setStudentEmail(student, normalized));
    }

    @Transactional
    public void syncRecruiterEmail(UUID recruiterId, String email) {
        if (recruiterId == null || email == null || email.isBlank()) {
            return;
        }
        String normalized = normalize(email);
        userRepo.findByRecruiter_Id(recruiterId).ifPresent(user -> applyAccountEmail(user, normalized));
        recruiterRepo.findById(recruiterId).ifPresent(recruiter -> setRecruiterEmail(recruiter, normalized));
    }

    private void applyAccountEmail(UserEnt user, String email) {
        String current = user.getRegistrationEmail();
        if (current != null && current.equalsIgnoreCase(email)) {
            return;
        }
        requireFree(email, user.getId());
        user.setRegistrationEmail(email);
        user.setEmailVerified(false);
        user.setEmailOtpHash(null);
        user.setEmailOtpExpiresAt(null);
        userRepo.save(user);
    }

    private void deleteAccount(UserEnt user) {
        UUID studentId = user.getStudent() == null ? null : user.getStudent().getId();
        UUID recruiterId = user.getRecruiter() == null ? null : user.getRecruiter().getId();
        userRepo.delete(user);
        if (studentId != null) {
            studentRepo.deleteById(studentId);
        }
        if (recruiterId != null) {
            recruiterRepo.deleteById(recruiterId);
        }
    }

    private List<UserEnt> holders(String email) {
        return userRepo.findFrontendUsersByNormalizedEmail(normalize(email), FRONTEND_ROLES);
    }

    private static boolean replaceable(UserEnt user) {
        if (user.isEmailVerified()) {
            return false;
        }
        if (user.getRole() == RoleEnum.STUDENT) {
            return user.getAccountStatus() == AccountStatus.REGISTRATION;
        }
        if (user.getRole() == RoleEnum.RECRUITER) {
            return user.getAccountStatus() == AccountStatus.PENDING_APPROVAL;
        }
        return false;
    }

    private static void setStudentEmail(StudentEnt student, String email) {
        if (student.getUserInformation() == null) {
            student.setUserInformation(new UserInformation());
        }
        student.getUserInformation().setEmail(email);
    }

    private static void setRecruiterEmail(RecruiterEnt recruiter, String email) {
        if (recruiter.getUserInformation() == null) {
            recruiter.setUserInformation(new UserInformation());
        }
        recruiter.getUserInformation().setEmail(email);
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
