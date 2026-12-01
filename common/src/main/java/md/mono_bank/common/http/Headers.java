package md.mono_bank.common.http;

import md.mono_bank.common.exception.BusinessException;

/**
 * Заголовки, которые ставит Gateway после проверки JWT.
 * Публичные контроллеры берут customerId ТОЛЬКО отсюда, никогда из тела запроса.
 */
public final class Headers {

    public static final String USER_ID = "X-User-Id";
    public static final String CUSTOMER_ID = "X-Customer-Id";
    public static final String ROLE = "X-Role";

    public static final String ROLE_CUSTOMER = "CUSTOMER";
    public static final String ROLE_EMPLOYEE = "EMPLOYEE";

    private Headers() {
    }

    /** Бросает 403, если запрос пришёл не от сотрудника. */
    public static void requireEmployee(String role) {
        if (!ROLE_EMPLOYEE.equals(role)) {
            throw BusinessException.forbidden();
        }
    }

    /** Бросает 403, если запрос пришёл не от клиента (например, сотрудник пытается сделать перевод). */
    public static void requireCustomer(String role) {
        if (!ROLE_CUSTOMER.equals(role)) {
            throw BusinessException.forbidden();
        }
    }
}
