package vn.bluemoon.billing.service;

import java.sql.SQLException;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Locale;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import vn.bluemoon.billing.dto.BillingGenerationResultResponse;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.common.exception.ConflictException;

@Service
public class BillingGenerationService {

    private static final int MAX_ATTEMPTS = 3;

    private final BillingGenerationTransactionService transactionService;

    public BillingGenerationService(BillingGenerationTransactionService transactionService) {
        this.transactionService = transactionService;
    }

    public BillingGenerationResultResponse generate(
            int year,
            int month,
            LocalDate dueDate,
            Long actorUserId) {
        try {
            YearMonth.of(year, month);
            } catch (DateTimeException exception) {
            throw new BusinessRuleException("Invalid billing year or month", exception);
        }
        if (year < 2000 || year > 2100) {
            throw new BusinessRuleException("Billing year must be between 2000 and 2100");
        }
        if (dueDate == null) {
            throw new BusinessRuleException("dueDate must not be null");
        }

        DataIntegrityViolationException lastRace = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                return transactionService.generateOnce(year, month, dueDate, actorUserId);
            } catch (DataIntegrityViolationException exception) {
                if (!isCollectionPeriodCreationRace(exception)) {
                    throw exception;
                }
                lastRace = exception;
            }
        }
        throw new ConflictException(
                "Could not create or lock the collection period after " + MAX_ATTEMPTS + " attempts",
                lastRace);
    }

    private static boolean isCollectionPeriodCreationRace(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation
                    && violation.getConstraintName() != null
                    && violation.getConstraintName().toLowerCase(Locale.ROOT).contains("uk_periods")) {
                return true;
            }
            if (cause instanceof SQLException sqlException) {
                String message = sqlException.getMessage();
                if (message != null
                        && message.toLowerCase(Locale.ROOT).contains("uk_periods")) {
                    return true;
                }
            }
        }
        return false;
    }
}
