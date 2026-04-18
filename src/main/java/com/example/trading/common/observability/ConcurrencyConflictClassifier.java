package com.example.trading.common.observability;

import java.sql.SQLException;
import org.springframework.dao.DeadlockLoserDataAccessException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Component;

@Component
public class ConcurrencyConflictClassifier {

    public String classify(PessimisticLockingFailureException exception) {
        /*
         * MySQL 동시성 예외는 Spring DAO 예외, JDBC SQLException, vendor 메시지 중
         * 어느 계층에 단서가 남는지 상황마다 다르다. 운영 metric에서는 같은 409 응답이어도
         * deadlock과 lock timeout을 분리해서 봐야 하므로 cause chain 전체를 확인한다.
         */
        if (hasSqlErrorCode(exception, 1205)
                || containsMessage(exception, "lock wait timeout")
                || containsMessage(exception, "timeout")) {
            return "lock_timeout";
        }
        if (hasCause(exception, DeadlockLoserDataAccessException.class)
                || hasSqlErrorCode(exception, 1213)
                || hasSqlState(exception, "40001")
                || containsMessage(exception, "deadlock")) {
            return "deadlock";
        }
        return "lock_acquisition_failure";
    }

    private static boolean hasCause(Throwable throwable, Class<? extends Throwable> causeType) {
        Throwable current = throwable;
        while (current != null) {
            if (causeType.isInstance(current)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static boolean hasSqlErrorCode(Throwable throwable, int errorCode) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof SQLException sqlException && sqlException.getErrorCode() == errorCode) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static boolean hasSqlState(Throwable throwable, String sqlState) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof SQLException sqlException && sqlState.equals(sqlException.getSQLState())) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static boolean containsMessage(Throwable throwable, String token) {
        /*
         * 일부 lock timeout은 MySQL error code 1205가 직접 노출되지 않고
         * "Lock wait timeout exceeded" 같은 메시지만 남을 수 있다.
         * 이 fallback은 vendor wrapping 차이 때문에 metric reason이 누락되는 것을 줄이기 위한 것이다.
         */
        String lowerCaseToken = token.toLowerCase(java.util.Locale.ROOT);
        Throwable current = throwable;
        while (current != null) {
            String message = current.getMessage();
            if (message != null && message.toLowerCase(java.util.Locale.ROOT).contains(lowerCaseToken)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
