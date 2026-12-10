package com.sixpack.audit;

import com.sixpack.shared.ApiException;
import java.util.Locale;

/** Every kind of event the audit trail records. The name is what is stored and what the admin API filters on. */
public enum AuditAction {
    PRODUCT_CREATED, PRODUCT_UPDATED, PRODUCT_DELETED,
    CATEGORY_CREATED, CATEGORY_UPDATED, CATEGORY_DELETED,
    COUPON_CREATED, COUPON_UPDATED, COUPON_DELETED,
    ORDER_PLACED, ORDER_STATUS_CHANGED, ORDER_DELETED, ORDER_REFUNDED,
    USER_REGISTERED, USER_ROLE_CHANGED, USER_STATUS_CHANGED, USER_ERASED, ACCOUNT_DELETED_SELF,
    PROFILE_UPDATED, ADDRESS_ADDED, ADDRESS_UPDATED, ADDRESS_DELETED,
    LOGIN_SUCCEEDED, LOGIN_FAILED, LOGIN_BLOCKED_SUSPENDED,
    PASSWORD_RESET_REQUESTED, PASSWORD_RESET_COMPLETED, EMAIL_VERIFIED,
    CONSENT_CHANGED,
    /** A verified buyer rated a product, or changed their rating. */
    PRODUCT_RATED,
    /** Platform administrator actions, recorded in the affected store's own log. */
    TENANT_CREATED, TENANT_UPDATED, TENANT_STATUS_CHANGED,
    TENANT_EXPORTED, TENANT_PURGED,
    /** The store admin's own shop rules and storefront details. */
    STORE_SETTINGS_UPDATED,
    /** A store's marketing tag IDs saved or cleared, and a provider disconnected (Admin → Marketing). */
    INTEGRATION_UPDATED, INTEGRATION_DISCONNECTED,
    /** The store's product feed turned on or off, and its address replaced (Admin → Marketing). */
    FEED_UPDATED, FEED_TOKEN_ROTATED,
    /** An owner sent a test event to Meta or Google from Admin → Marketing. */
    INTEGRATION_TESTED,
    /** A dashboard table downloaded as CSV (the customer table holds personal data). */
    ANALYTICS_EXPORTED;

    public static AuditAction parse(String value) {
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("action: unknown action");
        }
    }
}
