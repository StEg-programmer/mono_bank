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

    public static void owner(UUID expectedCustomerId, UUID actualCustomerId) {
        if (actualCustomerId == null || !actualCustomerId.equals(expectedCustomerId)) {
            throw ApiException.notFound();
        }
    }
}
