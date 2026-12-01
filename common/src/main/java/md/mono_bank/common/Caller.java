package md.mono_bank.common;

import java.util.UUID;

public final class Caller {
    private Caller() {
    }

    public static UUID customer(UUID customerId, String role) {
        if (!"CUSTOMER".equals(role)) {
            throw new ApiException(403, "FORBIDDEN", "Customer role required");
        }
        if (customerId == null) {
            throw new ApiException(400, "INVALID_REQUEST", "X-Customer-Id required");
        }
        return customerId;
    }

    public static void employee(String role) {
        if (!"EMPLOYEE".equals(role)) {
            throw new ApiException(403, "FORBIDDEN", "Employee role required");
        }
    }

    public static void knownRole(String role) {
        if (!"CUSTOMER".equals(role) && !"EMPLOYEE".equals(role)) {
            throw new ApiException(403, "FORBIDDEN", "Unknown role");
        }
    }

    /** Null means an employee may read an existing resource by its ID. Never use for writes. */
    public static UUID readCustomer(UUID customerId, String role) {
        knownRole(role);
        return "EMPLOYEE".equals(role) ? null : customer(customerId, role);
    }

    public static UUID listCustomer(UUID customerId, String role, UUID targetCustomerId) {
        knownRole(role);
        if ("CUSTOMER".equals(role)) {
            return customer(customerId, role);
        }
        if (targetCustomerId == null) {
            throw new ApiException(400, "INVALID_REQUEST", "customerId query parameter required");
        }
        return targetCustomerId;
    }

    public static void owner(UUID expectedCustomerId, UUID actualCustomerId) {
        if (actualCustomerId == null || !actualCustomerId.equals(expectedCustomerId)) {
            throw ApiException.notFound();
        }
    }
}
